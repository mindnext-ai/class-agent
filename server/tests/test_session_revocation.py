from __future__ import annotations

import time
from pathlib import Path
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient

from app.core.security import create_access_token
from app.main import app
from app.services.session_store import SessionStore, get_session_store

HOST_HEADER = {"Host": "localhost"}


def test_logout_revokes_access_token_immediately() -> None:
    user_id = uuid4()
    token = create_access_token(user_id)
    headers = {**HOST_HEADER, "Authorization": f"Bearer {token}"}
    client = TestClient(app)

    ok_before = client.get("/api/v1/rag/status", headers=headers)
    assert ok_before.status_code == 200

    logout_resp = client.post("/api/v1/auth/logout", headers=headers, json={})
    assert logout_resp.status_code == 200
    assert logout_resp.json()["status"] == "logged_out"

    blocked_after = client.get("/api/v1/rag/status", headers=headers)
    assert blocked_after.status_code == 401
    assert "revoked" in blocked_after.json()["detail"].lower()


def test_refresh_token_rotation_and_replay_revokes_family(tmp_path: Path) -> None:
    store = SessionStore(db_path=tmp_path / "sessions.db")
    try:
        user_id = str(uuid4())
        tok1 = store.issue_refresh_token(user_id, ttl_seconds=3600)

        owner, tok2 = store.rotate_refresh_token(tok1, ttl_seconds=3600)
        assert owner == user_id
        assert tok2 != tok1

        # Replaying tok1 must detect reuse and revoke the entire session family.
        with pytest.raises(ValueError, match="replay"):
            store.rotate_refresh_token(tok1, ttl_seconds=3600)

        # tok2 belongs to the compromised family and must now also be rejected.
        with pytest.raises(ValueError, match="revoked"):
            store.rotate_refresh_token(tok2, ttl_seconds=3600)
    finally:
        store.close()


def test_logout_also_revokes_supplied_refresh_token() -> None:
    user_id = uuid4()
    store = get_session_store()
    refresh_token = store.issue_refresh_token(str(user_id), ttl_seconds=3600)
    access_token = create_access_token(user_id)
    headers = {**HOST_HEADER, "Authorization": f"Bearer {access_token}"}

    client = TestClient(app)
    resp = client.post("/api/v1/auth/logout", headers=headers, json={"refresh_token": refresh_token})
    assert resp.status_code == 200

    with pytest.raises(ValueError, match="revoked"):
        store.rotate_refresh_token(refresh_token, ttl_seconds=3600)


def test_prune_expired_revoked_jti(tmp_path: Path) -> None:
    store = SessionStore(db_path=tmp_path / "prune.db")
    try:
        now = time.time()
        store._conn.execute(
            "INSERT INTO revoked_tokens (jti, expires_at) VALUES (?, ?)",
            ("expired-jti", now - 10),
        )
        store._conn.execute(
            "INSERT INTO revoked_tokens (jti, expires_at) VALUES (?, ?)",
            ("active-jti", now + 3600),
        )
        store._conn.commit()

        removed = store.prune_expired(now=now)
        assert removed == 1
        assert not store.is_jti_revoked("expired-jti")
        assert store.is_jti_revoked("active-jti")
    finally:
        store.close()
