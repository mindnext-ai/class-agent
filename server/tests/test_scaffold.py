from __future__ import annotations

from fastapi.testclient import TestClient

from app.core.config import Settings
from app.core.security import create_access_token, decode_access_token
from app.main import app
from app.providers.registry import build_providers


def test_settings_defaults() -> None:
    settings = Settings(_env_file=None)
    assert settings.llm_fast_model == "agnes"
    assert settings.llm_strong_model == "agnes"
    assert settings.asr_realtime_model == "paraformer-realtime-v2"
    assert settings.asr_offline_model == "paraformer-v2"


def test_jwt_roundtrip() -> None:
    token = create_access_token("12345678-1234-5678-1234-567812345678", expires_minutes=5)
    assert decode_access_token(token) == "12345678-1234-5678-1234-567812345678"


def test_provider_registry_init() -> None:
    registry = build_providers(Settings(_env_file=None))
    assert registry.llm_fast.model_name == "agnes"
    assert registry.llm_strong.model_name == "agnes"
    assert registry.embedding.dim == 1024


def test_health_endpoint() -> None:
    client = TestClient(app)
    resp = client.get("/api/v1/health", headers={"Host": "localhost"})
    assert resp.status_code == 200
    body = resp.json()
    assert body["status"] == "ok"
    assert "llm_fast_model" in body["ai"]
    assert "api_key" not in str(body).lower()
