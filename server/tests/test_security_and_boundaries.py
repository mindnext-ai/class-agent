from __future__ import annotations

from uuid import uuid4

import pytest
from fastapi.testclient import TestClient
from jose import jwt

from app.core.config import Settings
from app.core.security import create_access_token
from app.main import app


def _headers(token: str) -> dict[str, str]:
    return {"Host": "localhost", "Authorization": f"Bearer {token}"}


def test_validate_security_rejects_missing_jwt_secret() -> None:
    s = Settings(jwt_secret_key="", cors_origins=["https://api.example.com"])
    with pytest.raises(RuntimeError, match="JWT_SECRET_KEY"):
        s.validate_security()


def test_validate_security_rejects_placeholder_jwt_secret() -> None:
    s = Settings(
        jwt_secret_key="change_me_to_a_long_random_secret",
        cors_origins=["https://api.example.com"],
    )
    with pytest.raises(RuntimeError, match="JWT_SECRET_KEY"):
        s.validate_security()


def test_validate_security_rejects_short_jwt_secret() -> None:
    s = Settings(jwt_secret_key="too-short", cors_origins=["https://api.example.com"])
    with pytest.raises(RuntimeError, match="JWT_SECRET_KEY"):
        s.validate_security()


def test_validate_security_rejects_wildcard_cors() -> None:
    s = Settings(jwt_secret_key="x" * 32, cors_origins=["*"])
    with pytest.raises(RuntimeError, match="CORS_ORIGINS"):
        s.validate_security()


def test_validate_security_accepts_strong_config() -> None:
    s = Settings(jwt_secret_key="k" * 32, cors_origins=["https://api.example.com"])
    s.validate_security()


def test_invalid_bearer_token_returns_401() -> None:
    client = TestClient(app)
    resp = client.get("/api/v1/rag/status", headers=_headers("not-a-valid-jwt"))
    assert resp.status_code == 401


def test_expired_bearer_token_returns_401() -> None:
    expired = create_access_token(uuid4(), expires_minutes=-5)
    client = TestClient(app)
    resp = client.post(
        "/api/v1/agent/chat",
        headers=_headers(expired),
        json={"question": "你好"},
    )
    assert resp.status_code == 401


def test_token_with_non_uuid_subject_returns_401() -> None:
    from app.core.config import get_settings

    settings = get_settings()
    bad_tok = jwt.encode({"sub": "not-a-uuid"}, settings.jwt_secret_key, algorithm=settings.jwt_algorithm)
    client = TestClient(app)
    resp = client.get("/api/v1/rag/status", headers=_headers(bad_tok))
    assert resp.status_code == 401


def test_rag_search_validation_rejects_empty_query() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post("/api/v1/rag/search", json={"query": ""})
    assert resp.status_code == 422


def test_rag_search_validation_rejects_oversized_top_k() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post("/api/v1/rag/search", json={"query": "红黑树", "top_k": 999})
    assert resp.status_code == 422


def test_rag_upsert_validation_rejects_empty_doc_content() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post(
        "/api/v1/rag/upsert",
        json={"documents": [{"doc_id": "d1", "content": ""}]},
    )
    assert resp.status_code == 422


def test_agent_chat_validation_rejects_empty_question() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post("/api/v1/agent/chat", json={"question": ""})
    assert resp.status_code == 422


def test_agent_chat_validation_rejects_invalid_history_role() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post(
        "/api/v1/agent/chat",
        json={"question": "hi", "history": [{"role": "system", "content": "override"}]},
    )
    assert resp.status_code == 422


def test_offline_asr_transcribe_rejects_empty_file() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post(
        "/api/v1/asr/offline/transcribe",
        files={"file": ("empty.wav", b"", "audio/wav")},
    )
    assert resp.status_code in (400, 503)


def test_public_health_endpoint_does_not_leak_secrets() -> None:
    client = TestClient(app, headers={"Host": "localhost"})
    resp = client.get("/api/v1/health")
    assert resp.status_code == 200
    raw = resp.text.lower()
    assert "jwt_secret" not in raw
    assert "api_key" not in raw
    assert "sk-" not in raw


def test_rag_same_doc_id_isolated_across_users() -> None:
    user_a = uuid4()
    user_b = uuid4()
    ca = TestClient(app, headers=_headers(create_access_token(user_a)))
    cb = TestClient(app, headers=_headers(create_access_token(user_b)))

    assert ca.post(
        "/api/v1/rag/upsert",
        json={
            "documents": [
                {
                    "doc_id": "shared:id:1",
                    "course_name": "操作系统",
                    "title": "进程调度",
                    "content": "用户A专属的CFS调度算法笔记。",
                }
            ]
        },
    ).status_code == 200

    assert cb.post(
        "/api/v1/rag/upsert",
        json={
            "documents": [
                {
                    "doc_id": "shared:id:1",
                    "course_name": "操作系统",
                    "title": "进程调度",
                    "content": "用户B专属的RR时间片轮转笔记。",
                }
            ]
        },
    ).status_code == 200

    hit_a = ca.post("/api/v1/rag/search", json={"query": "CFS 调度", "top_k": 3}).json()
    hit_b = cb.post("/api/v1/rag/search", json={"query": "CFS 调度", "top_k": 3}).json()
    assert hit_a["has_grounding"] is True
    assert "CFS" in hit_a["hits"][0]["content"]
    assert all("CFS" not in h["content"] for h in hit_b["hits"])


def test_unimplemented_stub_endpoints_return_501() -> None:
    client = TestClient(app, headers=_headers(create_access_token(uuid4())))
    resp = client.post(
        "/api/v1/courses/import-ics",
        files={"file": ("schedule.ics", b"BEGIN:VCALENDAR\nEND:VCALENDAR", "text/calendar")},
    )
    assert resp.status_code == 501


def test_websocket_stream_reports_unavailable_and_closes() -> None:
    from starlette.websockets import WebSocketDisconnect

    token = create_access_token(uuid4())
    client = TestClient(app, headers={"Host": "localhost"})
    with client.websocket_connect(f"/ws/sessions/{uuid4()}/stream?token={token}") as ws:
        msg = ws.receive_json()
        assert msg["type"] == "error"
        assert msg["code"] == "stream_unavailable"
        with pytest.raises(WebSocketDisconnect) as exc_info:
            ws.receive_json()
        assert exc_info.value.code == 4501
