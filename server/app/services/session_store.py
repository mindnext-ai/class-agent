from __future__ import annotations

import hashlib
import secrets
import sqlite3
import threading
import time
from pathlib import Path
from typing import Optional
from uuid import uuid4

_DEFAULT_DB_PATH = Path(__file__).resolve().parents[2] / "data" / "auth_sessions.db"


def _hash_token(raw_token: str) -> str:
    return hashlib.sha256(raw_token.encode("utf-8")).hexdigest()


class SessionStore:
    """SQLite-backed revocation blocklist and rotating refresh-token store.

    Stored alongside rag_index.db in server/data/ so the existing Docker ragdata volume
    persists session revocations and refresh token families across API restarts.
    """

    def __init__(self, db_path: Optional[Path] = None) -> None:
        self.db_path = Path(db_path) if db_path else _DEFAULT_DB_PATH
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._conn = sqlite3.connect(str(self.db_path), check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._init_schema()

    def close(self) -> None:
        with self._lock:
            self._conn.close()

    def _init_schema(self) -> None:
        with self._lock:
            self._conn.execute("PRAGMA journal_mode=WAL;")
            self._conn.execute("PRAGMA synchronous=FULL;")
            self._conn.execute(
                """CREATE TABLE IF NOT EXISTS revoked_tokens (
                    jti TEXT PRIMARY KEY,
                    expires_at REAL NOT NULL
                )"""
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS ix_revoked_tokens_exp ON revoked_tokens(expires_at)"
            )
            self._conn.execute(
                """CREATE TABLE IF NOT EXISTS refresh_tokens (
                    token_hash TEXT PRIMARY KEY,
                    family_id TEXT NOT NULL,
                    user_id TEXT NOT NULL,
                    expires_at REAL NOT NULL,
                    created_at REAL NOT NULL,
                    rotated_at REAL,
                    revoked_at REAL
                )"""
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS ix_refresh_tokens_family ON refresh_tokens(family_id)"
            )
            self._conn.execute(
                "CREATE INDEX IF NOT EXISTS ix_refresh_tokens_user ON refresh_tokens(user_id)"
            )
            self._conn.commit()

    def _prune_expired_locked(self, now: float) -> int:
        cur = self._conn.execute("DELETE FROM revoked_tokens WHERE expires_at <= ?", (now,))
        self._conn.execute("DELETE FROM refresh_tokens WHERE expires_at <= ?", (now,))
        return cur.rowcount

    def prune_expired(self, now: Optional[float] = None) -> int:
        ts = time.time() if now is None else now
        with self._lock, self._conn:
            return self._prune_expired_locked(ts)

    def revoke_jti(self, jti: str, expires_at: float) -> None:
        if not jti:
            return
        now = time.time()
        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            self._prune_expired_locked(now)
            if expires_at > now:
                self._conn.execute(
                    """INSERT INTO revoked_tokens (jti, expires_at) VALUES (?, ?)
                       ON CONFLICT(jti) DO UPDATE SET expires_at = MAX(excluded.expires_at, revoked_tokens.expires_at)""",
                    (jti, float(expires_at)),
                )

    def is_jti_revoked(self, jti: str) -> bool:
        if not jti:
            return False
        now = time.time()
        with self._lock:
            row = self._conn.execute(
                "SELECT expires_at FROM revoked_tokens WHERE jti = ?",
                (jti,),
            ).fetchone()
            return row is not None and float(row["expires_at"]) > now

    def issue_refresh_token(
        self,
        user_id: str,
        *,
        ttl_seconds: int = 30 * 86400,
        family_id: Optional[str] = None,
    ) -> str:
        raw = secrets.token_urlsafe(48)
        token_hash = _hash_token(raw)
        now = time.time()
        fam = family_id or str(uuid4())
        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            self._prune_expired_locked(now)
            self._conn.execute(
                """INSERT INTO refresh_tokens (
                       token_hash, family_id, user_id, expires_at, created_at, rotated_at, revoked_at
                   ) VALUES (?, ?, ?, ?, ?, NULL, NULL)""",
                (token_hash, fam, str(user_id), now + max(1, ttl_seconds), now),
            )
        return raw

    def rotate_refresh_token(
        self,
        raw_token: str,
        *,
        ttl_seconds: int = 30 * 86400,
    ) -> tuple[str, str]:
        """Validate and rotate a refresh token.

        If an already-rotated token is replayed, revoke the entire token family immediately
        and raise ValueError so the caller must re-authenticate.
        """
        if not raw_token or len(raw_token) > 256:
            raise ValueError("Invalid refresh token")
        token_hash = _hash_token(raw_token)
        now = time.time()
        new_raw = secrets.token_urlsafe(48)
        new_hash = _hash_token(new_raw)
        replay_detected = False

        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            row = self._conn.execute(
                """SELECT family_id, user_id, expires_at, rotated_at, revoked_at
                   FROM refresh_tokens WHERE token_hash = ?""",
                (token_hash,),
            ).fetchone()
            if row is None:
                raise ValueError("Unknown refresh token")
            if row["revoked_at"] is not None or float(row["expires_at"]) <= now:
                raise ValueError("Expired or revoked refresh token")
            if row["rotated_at"] is not None:
                # Commit family revocation so replay defense persists even though we raise.
                self._conn.execute(
                    "UPDATE refresh_tokens SET revoked_at = ? WHERE family_id = ? AND revoked_at IS NULL",
                    (now, row["family_id"]),
                )
                replay_detected = True
            else:
                self._conn.execute(
                    "UPDATE refresh_tokens SET rotated_at = ? WHERE token_hash = ?",
                    (now, token_hash),
                )
                self._conn.execute(
                    """INSERT INTO refresh_tokens (
                           token_hash, family_id, user_id, expires_at, created_at, rotated_at, revoked_at
                       ) VALUES (?, ?, ?, ?, ?, NULL, NULL)""",
                    (new_hash, row["family_id"], row["user_id"], now + max(1, ttl_seconds), now),
                )
                user_id = str(row["user_id"])

        if replay_detected:
            raise ValueError("Refresh token replay detected; session family revoked")
        return user_id, new_raw

    def revoke_refresh_token(self, raw_token: str) -> bool:
        if not raw_token or len(raw_token) > 256:
            return False
        token_hash = _hash_token(raw_token)
        now = time.time()
        with self._lock, self._conn:
            self._conn.execute("BEGIN IMMEDIATE")
            row = self._conn.execute(
                "SELECT family_id FROM refresh_tokens WHERE token_hash = ?",
                (token_hash,),
            ).fetchone()
            if row is None:
                return False
            cur = self._conn.execute(
                "UPDATE refresh_tokens SET revoked_at = ? WHERE family_id = ? AND revoked_at IS NULL",
                (now, row["family_id"]),
            )
            return cur.rowcount > 0

    def revoke_user_families(self, user_id: str) -> int:
        now = time.time()
        with self._lock, self._conn:
            cur = self._conn.execute(
                "UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL",
                (now, str(user_id)),
            )
            return cur.rowcount


_store_instance: Optional[SessionStore] = None
_store_lock = threading.Lock()


def get_session_store() -> SessionStore:
    global _store_instance
    if _store_instance is None:
        with _store_lock:
            if _store_instance is None:
                _store_instance = SessionStore()
    return _store_instance
