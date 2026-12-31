from __future__ import annotations

import logging
import math
import re
import sqlite3
import struct
import threading
import time
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Optional

import httpx

from app.core.config import get_settings

logger = logging.getLogger(__name__)

_CJK_RUN_RE = re.compile(r"[\u4e00-\u9fff]+")
_ASCII_TOKEN_RE = re.compile(r"[a-zA-Z0-9_+#'.-]+")
_DEFAULT_DB_PATH = Path(__file__).resolve().parents[2] / "data" / "rag_index.db"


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

    def __init__(self, db_path: Optional[Path] = None) -> None:
        self.db_path = Path(db_path) if db_path else _DEFAULT_DB_PATH
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.Lock()
        self._conn = sqlite3.connect(str(self.db_path), check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._init_schema()

    def _init_schema(self) -> None:
        with self._lock:
            self._conn.execute("PRAGMA journal_mode=WAL;")
            self._conn.execute("PRAGMA synchronous=NORMAL;")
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
        settings = get_settings()
        return bool(settings.embedding_base_url.strip() and settings.embedding_api_key.strip())

    def fetch_embeddings_sync(self, texts: list[str]) -> Optional[list[list[float]]]:
        settings = get_settings()
        if not (settings.embedding_base_url.strip() and settings.embedding_api_key.strip()):
            return None
        if not texts:
            return []
        url = settings.embedding_base_url.rstrip("/") + "/embeddings"
        try:
            with httpx.Client(timeout=8.0) as client:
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

    def upsert_documents(self, docs: list[RagDocument], *, user_id: str = "", auto_embed: bool = True) -> int:
        if not docs:
            return 0
        owner = str(user_id)
        now = time.time()
        settings = get_settings()
        missing_idx = [i for i, d in enumerate(docs) if d.embedding is None]
        if auto_embed and missing_idx and self.embedding_enabled():
            texts = [f"{docs[i].course_name} {docs[i].title}\n{docs[i].content}" for i in missing_idx]
            embs = self.fetch_embeddings_sync(texts)
            if embs and len(embs) == len(missing_idx):
                for idx, vec in zip(missing_idx, embs):
                    docs[idx].embedding = vec

        upserted = 0
        with self._lock:
            for d in docs:
                scoped_id = f"{owner}::{d.doc_id}" if owner else d.doc_id
                emb_blob = _pack_embedding(d.embedding) if d.embedding else None
                emb_model = settings.embedding_model if d.embedding else None
                citation = d.citation_label or f"《{d.course_name}》· {d.title}" if d.course_name else d.title
                self._conn.execute(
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
                        embedding=COALESCE(excluded.embedding, rag_chunks.embedding),
                        embedding_model=COALESCE(excluded.embedding_model, rag_chunks.embedding_model),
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
            self._conn.commit()
        return upserted

    def delete_by_prefix(self, doc_id_prefix: str, *, user_id: str = "") -> int:
        owner = str(user_id)
        pattern = f"{owner}::{doc_id_prefix}%" if owner else f"{doc_id_prefix}%"
        with self._lock:
            rows = self._conn.execute(
                "SELECT doc_id FROM rag_chunks WHERE user_id = ? AND doc_id LIKE ?", (owner, pattern)
            ).fetchall()
            ids = [r["doc_id"] for r in rows]
            if not ids:
                return 0
            self._conn.execute("DELETE FROM rag_chunks WHERE user_id = ? AND doc_id LIKE ?", (owner, pattern))
            for doc_id in ids:
                self._conn.execute("DELETE FROM rag_chunks_fts WHERE doc_id = ?", (doc_id,))
            self._conn.commit()
            return len(ids)

    def search(
        self,
        query: str,
        *,
        user_id: str = "",
        course_name: Optional[str] = None,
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
        meta_by_id: dict[str, sqlite3.Row] = {}

        if query_embedding is None and self.embedding_enabled():
            embs = self.fetch_embeddings_sync([q])
            if embs:
                query_embedding = embs[0]

        with self._lock:
            if fts_q:
                try:
                    if course_name:
                        rows = self._conn.execute(
                            """
                            SELECT c.*, bm25(rag_chunks_fts, 0.0, 1.5, 2.5, 1.0, 0.0) AS rank_score
                            FROM rag_chunks_fts
                            JOIN rag_chunks c ON c.doc_id = rag_chunks_fts.doc_id
                            WHERE rag_chunks_fts MATCH ? AND c.user_id = ? AND c.course_name LIKE ?
                            ORDER BY rank_score ASC
                            LIMIT ?
                            """,
                            (fts_q, owner, f"%{course_name}%", max(top_k * 4, 20)),
                        ).fetchall()
                    else:
                        rows = self._conn.execute(
                            """
                            SELECT c.*, bm25(rag_chunks_fts, 0.0, 1.5, 2.5, 1.0, 0.0) AS rank_score
                            FROM rag_chunks_fts
                            JOIN rag_chunks c ON c.doc_id = rag_chunks_fts.doc_id
                            WHERE rag_chunks_fts MATCH ? AND c.user_id = ?
                            ORDER BY rank_score ASC
                            LIMIT ?
                            """,
                            (fts_q, owner, max(top_k * 4, 20)),
                        ).fetchall()
                    for idx, r in enumerate(rows):
                        doc_id = r["doc_id"]
                        bm25_ranks[doc_id] = idx + 1
                        bm25_scores[doc_id] = float(r["rank_score"])
                        meta_by_id[doc_id] = r
                except sqlite3.OperationalError as exc:
                    logger.warning("FTS5 query failed (%s): %s", fts_q, exc)

            if query_embedding:
                if course_name:
                    vec_rows = self._conn.execute(
                        "SELECT * FROM rag_chunks WHERE user_id = ? AND embedding IS NOT NULL AND course_name LIKE ?",
                        (owner, f"%{course_name}%"),
                    ).fetchall()
                else:
                    vec_rows = self._conn.execute(
                        "SELECT * FROM rag_chunks WHERE user_id = ? AND embedding IS NOT NULL",
                        (owner,),
                    ).fetchall()
                scored_vecs: list[tuple[float, sqlite3.Row]] = []
                for r in vec_rows:
                    vec = _unpack_embedding(r["embedding"])
                    sim = _cosine_similarity(query_embedding, vec)
                    if sim >= 0.48:
                        scored_vecs.append((sim, r))
                scored_vecs.sort(key=lambda x: x[0], reverse=True)
                for idx, (sim, r) in enumerate(scored_vecs[: max(top_k * 4, 20)]):
                    doc_id = r["doc_id"]
                    vec_ranks[doc_id] = idx + 1
                    vec_sims[doc_id] = sim
                    meta_by_id[doc_id] = r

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
