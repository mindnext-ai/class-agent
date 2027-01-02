from __future__ import annotations

import json
import logging
import math
import re
import sqlite3
import struct
import threading
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Optional, Protocol

logger = logging.getLogger(__name__)

_CJK_RUN_RE = re.compile(r"[\u4e00-\u9fff]+")
_ASCII_TOKEN_RE = re.compile(r"[a-zA-Z0-9_+#'.-]+")
_DEFAULT_DB_PATH = Path(__file__).resolve().parents[2] / "data" / "rag_index.db"


class EmbeddingSettings(Protocol):
    embedding_base_url: str
    embedding_api_key: str
    embedding_model: str


class StaleSnapshot(ValueError):
    """A newer snapshot of this collection is already committed."""


def tokenize_zh_hybrid(text: str) -> str:
    """Zero-dependency tokenizer for SQLite FTS5 that handles Chinese STEM terms + formulas + English.

    Emits CJK unigrams + bigrams alongside lowercased ASCII/math tokens so exact queries like
    '拉格朗日中值定理', '红黑树', '実験', 'TCP', 'f'(ξ)' match sharply without heavy NLP models.
    """
    if not text:
        return ""
    tokens: list[str] = []
    lower = text.lower()
    for m in _ASCII_TOKEN_RE.finditer(lower):
        tok = m.group(0).strip(".,;:")
        if tok:
            tokens.append(tok)
    for m in _CJK_RUN_RE.finditer(text):
        run = m.group(0)
        if len(run) == 1:
            tokens.append(run)
        else:
            # Bigrams capture phrase semantics sharply; add unigrams for short runs
            for i in range(len(run) - 1):
                tokens.append(run[i : i + 2])
            if len(run) <= 4:
                tokens.extend(list(run))
    return " ".join(tokens)


def _pack_embedding(vec: list[float]) -> bytes:
    return struct.pack(f"<{len(vec)}f", *vec)


def _unpack_embedding(blob: bytes) -> list[float]:
    if not blob:
        return []
    count = len(blob) // 4
    return list(struct.unpack(f"<{count}f", blob))


def _cosine_similarity(a: list[float], b: list[float]) -> float:
    if not a or not b or len(a) != len(b):
        return 0.0
    dot = 0.0
    na = 0.0
    nb = 0.0
    for x, y in zip(a, b):
        dot += x * y
        na += x * x
        nb += y * y
    denom = math.sqrt(na) * math.sqrt(nb)
    return dot / denom if denom > 0.0 else 0.0


def _build_fts_query(query: str) -> str:
    tokenized = tokenize_zh_hybrid(query)
    if not tokenized:
        return ""
    seen: list[str] = []
    for tok in tokenized.split():
        clean = tok.replace('"', "").replace("'", "").strip()
        if not clean:
            continue
        if clean not in seen:
            seen.append(clean)
        if len(seen) >= 24:
            break
    if not seen:
        return ""
    return " OR ".join(f'"{t}"' for t in seen)


@dataclass(slots=True)
class RagDocument:
    doc_id: str
    course_name: str
    source_kind: str  # "transcript" | "note" | "knowledge_point" | "todo" | "chapter" | "mindmap"
    title: str
    content: str
    citation_label: str = ""
    scope_type: str = "course"
    scope_id: str = ""
    embedding: Optional[list[float]] = None


@dataclass(slots=True)
class RagSearchHit:
    doc_id: str
    course_name: str
    source_kind: str
    title: str
    content: str
    citation_label: str
    score: float
    bm25_rank: Optional[int] = None
    vec_rank: Optional[int] = None

    def to_dict(self) -> dict[str, Any]:
        return {
            "doc_id": self.doc_id,
            "course_name": self.course_name,
            "source_kind": self.source_kind,
            "title": self.title,
            "content": self.content,
            "citation_label": self.citation_label,
            "score": round(self.score, 4),
            "bm25_rank": self.bm25_rank,
            "vec_rank": self.vec_rank,
        }


class RagStore:
    """Zero-burden single-file SQLite Hybrid RAG store (FTS5 BM25 + optional Cloud Embeddings + RRF).

    Memory footprint: ~15-35 MB for tens of thousands of course chunks; zero extra daemon.
    """

    def __init__(
        self, db_path: Optional[Path] = None, *, settings: Optional[EmbeddingSettings] = None
    ) -> None:
        if settings is None:
            from app.core.config import get_settings
            settings = get_settings()
        self.settings = settings
        self.db_path = Path(db_path) if db_path else _DEFAULT_DB_PATH
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.Lock()
        self._http_lock = threading.Lock()
        self._http_client: Any = None
        self._conn = sqlite3.connect(str(self.db_path), check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._init_schema()

    def close(self) -> None:
        with self._http_lock:
            client = self._http_client
            self._http_client = None
        if client is not None:
            try:
                client.close()
            except Exception:
                pass
        with self._lock:
            self._conn.close()

    def _get_http_client(self) -> Any:
        import httpx

        with self._http_lock:
            if self._http_client is None:
                self._http_client = httpx.Client(timeout=8.0)
            return self._http_client

    def _init_schema(self) -> None:
        with self._lock:
            self._conn.execute("PRAGMA journal_mode=WAL;")
            self._conn.execute("PRAGMA synchronous=FULL;")
            self._conn.execute(
                """CREATE TABLE IF NOT EXISTS rag_revisions (
                    user_id TEXT NOT NULL, prefix TEXT NOT NULL, revision INTEGER NOT NULL,
                    PRIMARY KEY (user_id, prefix)
                )"""
            )
            self._conn.execute(
                """CREATE TABLE IF NOT EXISTS rag_staging_batches (
                    user_id TEXT NOT NULL,
                    batch_id TEXT NOT NULL,
                    batch_index INTEGER NOT NULL,
                    batch_total INTEGER NOT NULL,
                    replace_prefix TEXT NOT NULL,
                    replace_revision INTEGER NOT NULL,
                    created_at REAL NOT NULL,
                    PRIMARY KEY (user_id, batch_id, batch_index)
                )"""
            )
            self._conn.execute(
                """CREATE TABLE IF NOT EXISTS rag_staging (
                    user_id TEXT NOT NULL,
                    batch_id TEXT NOT NULL,
                    batch_index INTEGER NOT NULL,
                    doc_id TEXT NOT NULL,
                    payload_json TEXT NOT NULL,
                    PRIMARY KEY (user_id, batch_id, batch_index, doc_id)
                )"""
            )
            self._conn.execute(
                """
                CREATE TABLE IF NOT EXISTS rag_chunks (
                    doc_id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL DEFAULT '',
                    scope_type TEXT NOT NULL DEFAULT 'course',
                    scope_id TEXT NOT NULL DEFAULT '',
                    course_name TEXT NOT NULL DEFAULT '',
                    source_kind TEXT NOT NULL DEFAULT 'note',
                    title TEXT NOT NULL DEFAULT '',
                    content TEXT NOT NULL DEFAULT '',
                    citation_label TEXT NOT NULL DEFAULT '',
                    embedding BLOB,
                    embedding_model TEXT,
                    updated_at REAL NOT NULL
                )
                """
            )
            cols = {r["name"] for r in self._conn.execute("PRAGMA table_info(rag_chunks)").fetchall()}
            if "user_id" not in cols:
                self._conn.execute("ALTER TABLE rag_chunks ADD COLUMN user_id TEXT NOT NULL DEFAULT ''")
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS ix_rag_chunks_course ON rag_chunks(course_name)"
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS ix_rag_chunks_user_course ON rag_chunks(user_id, course_name)"
            )
            self._conn.execute(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS rag_chunks_fts USING fts5(
                    doc_id UNINDEXED,
                    course_name_tok,
                    title_tok,
                    content_tok,
                    source_kind UNINDEXED
                )
                """
            )
            self._conn.commit()

    def embedding_enabled(self) -> bool:
        settings = self.settings
        return bool(settings.embedding_base_url.strip() and settings.embedding_api_key.strip())

    def fetch_embeddings_sync(self, texts: list[str]) -> Optional[list[list[float]]]:
        settings = self.settings
        if not (settings.embedding_base_url.strip() and settings.embedding_api_key.strip()):
            return None
        if not texts:
            return []
        url = settings.embedding_base_url.rstrip("/") + "/embeddings"
        try:
            client = self._get_http_client()
            resp = client.post(
                url,
                headers={"Authorization": f"Bearer {settings.embedding_api_key}"},
                json={"model": settings.embedding_model, "input": texts},
            )
            resp.raise_for_status()
            data = resp.json().get("data", [])
            data_sorted = sorted(data, key=lambda x: x.get("index", 0))
            return [item["embedding"] for item in data_sorted]
        except Exception as exc:
            logger.warning("Embedding API call failed, falling back to FTS5 BM25: %s", exc)
            return None

    def _fetch_embeddings_batched(
        self, texts: list[str], batch_size: int = 64
    ) -> Optional[list[list[float]]]:
        if not texts:
            return []
        all_vecs: list[list[float]] = []
        for start in range(0, len(texts), batch_size):
            chunk = texts[start : start + batch_size]
            vecs = self.fetch_embeddings_sync(chunk)
            if not vecs or len(vecs) != len(chunk):
                return None
            all_vecs.extend(vecs)
        return all_vecs

    def _prune_expired_staging(self, now: float, ttl_seconds: float = 3600.0) -> None:
        cutoff = now - ttl_seconds
        self._conn.execute(
            """DELETE FROM rag_staging
               WHERE EXISTS (
                   SELECT 1 FROM rag_staging_batches b
                   WHERE b.user_id = rag_staging.user_id
                     AND b.batch_id = rag_staging.batch_id
                     AND b.batch_index = rag_staging.batch_index
                     AND b.created_at < ?
               )""",
            (cutoff,),
        )
        self._conn.execute("DELETE FROM rag_staging_batches WHERE created_at < ?", (cutoff,))

    def _precompute_embeddings(self, docs: list[RagDocument]) -> None:
        missing_idx = [i for i, d in enumerate(docs) if d.embedding is None]
        if missing_idx and self.embedding_enabled():
            texts = [f"{docs[i].course_name} {docs[i].title}\n{docs[i].content}" for i in missing_idx]
            embs = self._fetch_embeddings_batched(texts)
            if embs and len(embs) == len(missing_idx):
                for idx, vec in zip(missing_idx, embs):
                    docs[idx].embedding = vec

    def _apply_replace_and_upsert_locked(
        self,
        docs: list[RagDocument],
        *,
        owner: str,
        now: float,
        replace_prefix: Optional[str],
        replace_revision: Optional[int],
    ) -> tuple[int, int]:
        settings = self.settings
        deleted = 0
        if replace_prefix is not None:
            previous = self._conn.execute(
                "SELECT revision FROM rag_revisions WHERE user_id = ? AND prefix = ?",
                (owner, replace_prefix),
            ).fetchone()
            if previous and (replace_revision is None or replace_revision <= previous["revision"]):
                raise StaleSnapshot("A newer or equal collection revision already exists")
            if replace_revision is not None:
                self._conn.execute(
                    """INSERT INTO rag_revisions (user_id, prefix, revision) VALUES (?, ?, ?)
                       ON CONFLICT(user_id, prefix) DO UPDATE SET revision = excluded.revision""",
                    (owner, replace_prefix, replace_revision),
                )
            # Prefix is literal: %, _, case and backslash have no wildcard semantics.
            prefix = f"{owner}::{replace_prefix}" if owner else replace_prefix
            args = (owner, prefix, prefix)
            match = "user_id = ? AND substr(doc_id, 1, length(?)) = ?"
            self._conn.execute(
                f"DELETE FROM rag_chunks_fts WHERE doc_id IN (SELECT doc_id FROM rag_chunks WHERE {match})",
                args,
            )
            deleted = self._conn.execute(f"DELETE FROM rag_chunks WHERE {match}", args).rowcount
        upserted = 0
        for d in docs:
            scoped_id = f"{owner}::{d.doc_id}" if owner else d.doc_id
            emb_blob = _pack_embedding(d.embedding) if d.embedding else None
            emb_model = settings.embedding_model if d.embedding else None
            citation = d.citation_label or f"《{d.course_name}》· {d.title}" if d.course_name else d.title
            cursor = self._conn.execute(
                """
                INSERT INTO rag_chunks (
                    doc_id, user_id, scope_type, scope_id, course_name, source_kind,
                    title, content, citation_label, embedding, embedding_model, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(doc_id) DO UPDATE SET
                    scope_type=excluded.scope_type,
                    scope_id=excluded.scope_id,
                    course_name=excluded.course_name,
                    source_kind=excluded.source_kind,
                    title=excluded.title,
                    content=excluded.content,
                    citation_label=excluded.citation_label,
                    embedding=excluded.embedding,
                    embedding_model=excluded.embedding_model,
                    updated_at=excluded.updated_at
                WHERE rag_chunks.user_id = excluded.user_id
                """,
                (
                    scoped_id,
                    owner,
                    d.scope_type,
                    d.scope_id,
                    d.course_name,
                    d.source_kind,
                    d.title,
                    d.content,
                    citation,
                    emb_blob,
                    emb_model,
                    now,
                ),
            )
            if cursor.rowcount != 1:
                raise ValueError("Conflicting document ownership")
            self._conn.execute("DELETE FROM rag_chunks_fts WHERE doc_id = ?", (scoped_id,))
            self._conn.execute(
                """
                INSERT INTO rag_chunks_fts (doc_id, course_name_tok, title_tok, content_tok, source_kind)
                VALUES (?, ?, ?, ?, ?)
                """,
                (
                    scoped_id,
                    tokenize_zh_hybrid(d.course_name),
                    tokenize_zh_hybrid(d.title),
                    tokenize_zh_hybrid(d.content),
                    d.source_kind,
                ),
            )
            upserted += 1
        return upserted, deleted

    def upsert_documents(self, docs: list[RagDocument], *, user_id: str = "", auto_embed: bool = True) -> int:
        count, _ = self.write_batch(docs, user_id=user_id, auto_embed=auto_embed)
        return count

    def write_batch(
        self,
        docs: list[RagDocument],
        *,
        user_id: str,
        auto_embed: bool = True,
        replace_prefix: Optional[str] = None,
        replace_revision: Optional[int] = None,
    ) -> tuple[int, int]:
        """Commit a complete owner-scoped batch, its FTS rows and revision together."""
        if replace_prefix is not None:
            if not replace_prefix.strip() or any(not d.doc_id.startswith(replace_prefix) for d in docs):
                raise ValueError("Invalid collection prefix or out-of-collection document")
        elif replace_revision is not None:
            raise ValueError("Revision requires a collection prefix")
        if len({d.doc_id for d in docs}) != len(docs):
            raise ValueError("Duplicate document in batch")
        owner = str(user_id)
        now = time.time()
        if auto_embed:
            self._precompute_embeddings(docs)

        # sqlite3.Connection's context manager rolls back both on write failures
        # and on a failed COMMIT. Acquire the database write lock before reading
        # the revision, including when multiple API processes share a WAL.
        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            return self._apply_replace_and_upsert_locked(
                docs,
                owner=owner,
                now=now,
                replace_prefix=replace_prefix,
                replace_revision=replace_revision,
            )

    def stage_and_commit_batch(
        self,
        docs: list[RagDocument],
        *,
        user_id: str,
        replace_prefix: Optional[str] = None,
        replace_revision: Optional[int] = None,
        batch_id: Optional[str] = None,
        batch_index: int = 0,
        batch_total: int = 1,
        auto_embed: bool = True,
    ) -> tuple[int, int, bool]:
        """Stage multi-batch snapshot uploads and atomically commit on the final batch.

        Returns (upserted, deleted, committed).
        """
        if batch_total == 1:
            if batch_index != 0:
                raise ValueError("batch_index must be 0 when batch_total is 1")
            upserted, deleted = self.write_batch(
                docs,
                user_id=user_id,
                auto_embed=auto_embed,
                replace_prefix=replace_prefix,
                replace_revision=replace_revision,
            )
            return upserted, deleted, True

        if not batch_id or not batch_id.strip() or len(batch_id) > 64:
            raise ValueError("batch_id is required for multi-batch sync")
        if batch_total < 1 or batch_total > 50 or batch_index < 0 or batch_index >= batch_total:
            raise ValueError("Invalid batch_index or batch_total")
        if not replace_prefix or not replace_prefix.strip():
            raise ValueError("replace_prefix is required for multi-batch sync")
        if replace_revision is None or replace_revision < 1:
            raise ValueError("replace_revision is required for multi-batch sync")
        if any(not d.doc_id.startswith(replace_prefix) for d in docs):
            raise ValueError("Out-of-collection document in batch")
        if len({d.doc_id for d in docs}) != len(docs):
            raise ValueError("Duplicate document in batch")

        owner = str(user_id)
        now = time.time()
        clean_batch_id = batch_id.strip()

        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            previous = self._conn.execute(
                "SELECT revision FROM rag_revisions WHERE user_id = ? AND prefix = ?",
                (owner, replace_prefix),
            ).fetchone()
            if previous and replace_revision <= previous["revision"]:
                raise StaleSnapshot("A newer or equal collection revision already exists")
            self._prune_expired_staging(now)
            self._conn.execute(
                "DELETE FROM rag_staging WHERE user_id = ? AND batch_id = ? AND batch_index = ?",
                (owner, clean_batch_id, batch_index),
            )
            self._conn.execute(
                """INSERT INTO rag_staging_batches (
                       user_id, batch_id, batch_index, batch_total,
                       replace_prefix, replace_revision, created_at
                   ) VALUES (?, ?, ?, ?, ?, ?, ?)
                   ON CONFLICT(user_id, batch_id, batch_index) DO UPDATE SET
                       batch_total=excluded.batch_total,
                       replace_prefix=excluded.replace_prefix,
                       replace_revision=excluded.replace_revision,
                       created_at=excluded.created_at""",
                (owner, clean_batch_id, batch_index, batch_total, replace_prefix, replace_revision, now),
            )
            for d in docs:
                payload = {
                    "doc_id": d.doc_id,
                    "course_name": d.course_name,
                    "source_kind": d.source_kind,
                    "title": d.title,
                    "content": d.content,
                    "citation_label": d.citation_label,
                    "scope_type": d.scope_type,
                    "scope_id": d.scope_id,
                }
                self._conn.execute(
                    """INSERT INTO rag_staging (user_id, batch_id, batch_index, doc_id, payload_json)
                       VALUES (?, ?, ?, ?, ?)""",
                    (owner, clean_batch_id, batch_index, d.doc_id, json.dumps(payload, ensure_ascii=False)),
                )

        if batch_index < batch_total - 1:
            return 0, 0, False

        with self._lock:
            meta_rows = self._conn.execute(
                """SELECT batch_index, batch_total, replace_prefix, replace_revision
                   FROM rag_staging_batches
                   WHERE user_id = ? AND batch_id = ?
                   ORDER BY batch_index ASC""",
                (owner, clean_batch_id),
            ).fetchall()
            expected_indices = set(range(batch_total))
            actual_indices = {int(r["batch_index"]) for r in meta_rows}
            if actual_indices != expected_indices:
                raise ValueError("Incomplete multi-batch upload: missing intermediate batches")
            for r in meta_rows:
                if (
                    int(r["batch_total"]) != batch_total
                    or r["replace_prefix"] != replace_prefix
                    or int(r["replace_revision"]) != replace_revision
                ):
                    raise ValueError("Mismatched metadata across staged batches")
            staged_rows = self._conn.execute(
                """SELECT payload_json FROM rag_staging
                   WHERE user_id = ? AND batch_id = ?
                   ORDER BY batch_index ASC, doc_id ASC""",
                (owner, clean_batch_id),
            ).fetchall()

        all_docs: list[RagDocument] = []
        seen_ids: set[str] = set()
        for r in staged_rows:
            item = json.loads(r["payload_json"])
            doc_id = item["doc_id"]
            if doc_id in seen_ids:
                raise ValueError("Duplicate document across staged batches")
            seen_ids.add(doc_id)
            all_docs.append(
                RagDocument(
                    doc_id=doc_id,
                    course_name=item.get("course_name", ""),
                    source_kind=item.get("source_kind", "note"),
                    title=item.get("title", ""),
                    content=item.get("content", ""),
                    citation_label=item.get("citation_label", ""),
                    scope_type=item.get("scope_type", "course"),
                    scope_id=item.get("scope_id", ""),
                )
            )

        if auto_embed:
            self._precompute_embeddings(all_docs)

        commit_time = time.time()
        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            upserted, deleted = self._apply_replace_and_upsert_locked(
                all_docs,
                owner=owner,
                now=commit_time,
                replace_prefix=replace_prefix,
                replace_revision=replace_revision,
            )
            self._conn.execute(
                "DELETE FROM rag_staging WHERE user_id = ? AND batch_id = ?",
                (owner, clean_batch_id),
            )
            self._conn.execute(
                "DELETE FROM rag_staging_batches WHERE user_id = ? AND batch_id = ?",
                (owner, clean_batch_id),
            )
        return upserted, deleted, True

    def delete_by_prefix(self, doc_id_prefix: str, *, user_id: str = "") -> int:
        _, deleted = self.write_batch([], user_id=user_id, replace_prefix=doc_id_prefix)
        return deleted

    def search(
        self,
        query: str,
        *,
        user_id: str = "",
        course_name: Optional[str] = None,
        scope_type: Optional[str] = None,
        scope_id: Optional[str] = None,
        top_k: int = 5,
        query_embedding: Optional[list[float]] = None,
        min_rrf_score: float = 0.008,
    ) -> list[RagSearchHit]:
        owner = str(user_id)
        q = query.strip()
        if not q:
            return []

        fts_q = _build_fts_query(q)
        bm25_ranks: dict[str, int] = {}
        bm25_scores: dict[str, float] = {}
        vec_ranks: dict[str, int] = {}
        vec_sims: dict[str, float] = {}
        meta_by_id: dict[str, dict[str, Any]] = {}
        vec_candidates: list[dict[str, Any]] = []

        if query_embedding is None and self.embedding_enabled():
            embs = self.fetch_embeddings_sync([q])
            if embs:
                query_embedding = embs[0]

        scope_sql = "c.user_id = ?"
        scope_args = [owner]
        if course_name:
            scope_sql += " AND c.course_name = ?"
            scope_args.append(course_name)
        if scope_type is not None or scope_id is not None:
            if not scope_type or not scope_id:
                raise ValueError("Both scope_type and scope_id are required")
            scope_sql += " AND c.scope_type = ? AND c.scope_id = ?"
            scope_args.extend([scope_type, scope_id])

        embedding_model = self.settings.embedding_model
        with self._lock:
            if fts_q:
                try:
                    rows = self._conn.execute(
                        f"""
                        SELECT c.*, bm25(rag_chunks_fts, 0.0, 1.5, 2.5, 1.0, 0.0) AS rank_score
                        FROM rag_chunks_fts
                        JOIN rag_chunks c ON c.doc_id = rag_chunks_fts.doc_id
                        WHERE rag_chunks_fts MATCH ? AND {scope_sql}
                        ORDER BY rank_score ASC
                        LIMIT ?
                        """,
                        (fts_q, *scope_args, max(top_k * 4, 20)),
                    ).fetchall()
                    for idx, r in enumerate(rows):
                        row_dict = dict(r)
                        doc_id = row_dict["doc_id"]
                        bm25_ranks[doc_id] = idx + 1
                        bm25_scores[doc_id] = float(row_dict["rank_score"])
                        meta_by_id[doc_id] = row_dict
                except sqlite3.OperationalError as exc:
                    logger.warning("FTS5 query failed (%s): %s", fts_q, exc)

            if query_embedding:
                vec_rows = self._conn.execute(
                    f"SELECT c.* FROM rag_chunks c WHERE {scope_sql} AND embedding IS NOT NULL AND embedding_model = ?",
                    (*scope_args, embedding_model),
                ).fetchall()
                vec_candidates = [dict(r) for r in vec_rows]

        # Run vector unpacking, cosine similarity, and sorting outside the SQLite lock.
        if query_embedding and vec_candidates:
            scored_vecs: list[tuple[float, dict[str, Any]]] = []
            for row_dict in vec_candidates:
                vec = _unpack_embedding(row_dict["embedding"])
                sim = _cosine_similarity(query_embedding, vec)
                if sim >= 0.48:
                    scored_vecs.append((sim, row_dict))
            scored_vecs.sort(key=lambda x: x[0], reverse=True)
            for idx, (sim, row_dict) in enumerate(scored_vecs[: max(top_k * 4, 20)]):
                doc_id = row_dict["doc_id"]
                vec_ranks[doc_id] = idx + 1
                vec_sims[doc_id] = sim
                meta_by_id[doc_id] = row_dict

        # Reciprocal Rank Fusion (RRF, k=60)
        all_ids = set(bm25_ranks.keys()) | set(vec_ranks.keys())
        if not all_ids:
            return []

        rrf_k = 60.0
        owner_prefix = f"{owner}::" if owner else ""
        hits: list[RagSearchHit] = []
        for doc_id in all_ids:
            r_score = 0.0
            if doc_id in bm25_ranks:
                r_score += 1.0 / (rrf_k + bm25_ranks[doc_id])
            if doc_id in vec_ranks:
                r_score += 1.15 / (rrf_k + vec_ranks[doc_id])
            if r_score < min_rrf_score:
                continue
            r = meta_by_id[doc_id]
            public_doc_id = doc_id.removeprefix(owner_prefix) if owner_prefix else doc_id
            hits.append(
                RagSearchHit(
                    doc_id=public_doc_id,
                    course_name=r["course_name"],
                    source_kind=r["source_kind"],
                    title=r["title"],
                    content=r["content"],
                    citation_label=r["citation_label"],
                    score=r_score,
                    bm25_rank=bm25_ranks.get(doc_id),
                    vec_rank=vec_ranks.get(doc_id),
                )
            )
        hits.sort(key=lambda h: h.score, reverse=True)
        return hits[:top_k]

    def stats(self, *, user_id: str = "") -> dict[str, Any]:
        owner = str(user_id)
        with self._lock:
            total = self._conn.execute(
                "SELECT COUNT(*) FROM rag_chunks WHERE user_id = ?", (owner,)
            ).fetchone()[0]
            with_emb = self._conn.execute(
                "SELECT COUNT(*) FROM rag_chunks WHERE user_id = ? AND embedding IS NOT NULL",
                (owner,),
            ).fetchone()[0]
            courses = self._conn.execute(
                "SELECT COUNT(DISTINCT course_name) FROM rag_chunks WHERE user_id = ? AND course_name != ''",
                (owner,),
            ).fetchone()[0]
        db_bytes = self.db_path.stat().st_size if self.db_path.exists() else 0
        return {
            "ready": True,
            "engine": "sqlite-fts5-hybrid-rrf",
            "db_file": self.db_path.name,
            "db_size_kb": round(db_bytes / 1024.0, 1),
            "document_count": total,
            "embedded_count": with_emb,
            "course_count": courses,
            "vector_api_configured": self.embedding_enabled(),
        }


_store_instance: Optional[RagStore] = None
_store_lock = threading.Lock()


def get_rag_store() -> RagStore:
    global _store_instance
    if _store_instance is None:
        with _store_lock:
            if _store_instance is None:
                _store_instance = RagStore()
    return _store_instance
