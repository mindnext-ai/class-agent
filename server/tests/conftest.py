from __future__ import annotations

import os
from pathlib import Path

import pytest

os.environ.setdefault("JWT_SECRET_KEY", "pytest-mock-jwt-secret-key-at-least-32-bytes")
os.environ.setdefault("CORS_ORIGINS", '["https://test.example.com"]')
os.environ.setdefault("ENV_LOCK_ENABLED", "false")


@pytest.fixture(autouse=True)
def isolated_rag_store(tmp_path: Path, monkeypatch: pytest.MonkeyPatch):
    """Redirect singleton RagStore to a temporary SQLite DB so tests never pollute server/data/rag_index.db."""
    import app.services.rag_store as rag_mod

    test_store = rag_mod.RagStore(db_path=tmp_path / "test_rag.db")
    monkeypatch.setattr(rag_mod, "_store_instance", test_store)
    try:
        yield test_store
    finally:
        test_store.close()
        monkeypatch.setattr(rag_mod, "_store_instance", None)


@pytest.fixture(autouse=True)
def isolated_session_store(tmp_path: Path, monkeypatch: pytest.MonkeyPatch):
    """Redirect singleton SessionStore to a temporary SQLite DB so tests never pollute server/data/auth_sessions.db."""
    import app.services.session_store as session_mod

    test_store = session_mod.SessionStore(db_path=tmp_path / "test_sessions.db")
    monkeypatch.setattr(session_mod, "_store_instance", test_store)
    try:
        yield test_store
    finally:
        test_store.close()
        monkeypatch.setattr(session_mod, "_store_instance", None)
