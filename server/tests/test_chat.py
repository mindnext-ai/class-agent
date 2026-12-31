from __future__ import annotations

from uuid import uuid4

from fastapi.testclient import TestClient

from app.core.security import create_access_token
from app.main import app


def _auth_headers() -> dict[str, str]:
    token = create_access_token(uuid4())
    return {"Host": "localhost", "Authorization": f"Bearer {token}"}


def test_agent_chat_requires_auth() -> None:
    client = TestClient(app, headers={"Host": "localhost"})
    r_chat = client.post("/api/v1/agent/chat", json={"question": "hello"})
    assert r_chat.status_code == 401

    r_stream = client.post("/api/v1/agent/chat/stream", json={"question": "hello"})
    assert r_stream.status_code == 401


def test_agent_chat_fallback_returns_honest_degraded_response() -> None:
    client = TestClient(app)
    resp = client.post(
        "/api/v1/agent/chat",
        headers=_auth_headers(),
        json={
            "question": "今晚我先做什么作业？",
            "soul": {
                "agent_name": "小研",
                "user_call_name": "阿远",
                "persona_preset": "strict_senior",
                "custom_prompt": "直接给重点",
            },
            "memories": ["晚上 20:00 后专注度最高"],
        },
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["provider"] in ("degraded", "llm_fast", "llm_strong")
    if body["provider"] == "degraded":
        assert "阿远" in body["answer"]
        assert body["citation_label"] is None
        assert "实验报告二" not in body["answer"]
        assert "拉格朗日" not in body["answer"]


def test_agent_chat_stream_authorized() -> None:
    client = TestClient(app)
    resp = client.post(
        "/api/v1/agent/chat/stream",
        headers=_auth_headers(),
        json={"question": "你好"},
    )
    assert resp.status_code == 200
    assert "data:" in resp.text
