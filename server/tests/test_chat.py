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


def test_agent_chat_stream_fast_pool_only_works(monkeypatch) -> None:
    import json
    import app.api.v1.chat as chat_mod
    from app.core.config import Settings

    class _FakeFastLlm:
        last_model = "fake-flash"

        async def stream_chat_text(self, **_kwargs):
            yield "快速池"
            yield "回复"

    class _FakeProviders:
        llm_fast = _FakeFastLlm()
        llm_strong = None

    monkeypatch.setattr(
        chat_mod,
        "get_settings",
        lambda: Settings(
            jwt_secret_key="k" * 32,
            cors_origins=["https://test.example.com"],
            llm_fast_base_url="https://fast.example.com/v1",
            llm_fast_api_key="sk-fast-mock",
            llm_fast_model="fake-flash",
            llm_strong_base_url="",
            llm_strong_api_key="",
        ),
    )
    monkeypatch.setattr(chat_mod, "get_providers", lambda: _FakeProviders())

    client = TestClient(app)
    resp = client.post(
        "/api/v1/agent/chat/stream",
        headers=_auth_headers(),
        json={"question": "解释什么是递归"},
    )
    assert resp.status_code == 200
    events = [
        json.loads(line[5:].strip())
        for line in resp.text.splitlines()
        if line.startswith("data:")
    ]
    assert events[0]["type"] == "meta"
    assert events[0]["provider"] == "llm_fast"
    assert events[0]["model"] == "fake-flash"
    assert "".join(e["text"] for e in events if e["type"] == "delta") == "快速池回复"
    assert events[-1]["type"] == "done"


def test_agent_chat_stream_emits_error_on_midstream_failure(monkeypatch) -> None:
    import json
    import app.api.v1.chat as chat_mod
    from app.core.config import Settings

    class _BrokenFastLlm:
        last_model = "fake-flash"

        async def stream_chat_text(self, **_kwargs):
            yield "前半段回答"
            raise RuntimeError("Upstream stream interrupted: reset")

    class _FakeProviders:
        llm_fast = _BrokenFastLlm()
        llm_strong = _BrokenFastLlm()

    monkeypatch.setattr(
        chat_mod,
        "get_settings",
        lambda: Settings(
            jwt_secret_key="k" * 32,
            cors_origins=["https://test.example.com"],
            llm_fast_base_url="https://fast.example.com/v1",
            llm_fast_api_key="sk-fast-mock",
            llm_fast_model="fake-flash",
            llm_strong_base_url="https://strong.example.com/v1",
            llm_strong_api_key="sk-strong-mock",
        ),
    )
    monkeypatch.setattr(chat_mod, "get_providers", lambda: _FakeProviders())

    client = TestClient(app)
    resp = client.post(
        "/api/v1/agent/chat/stream",
        headers=_auth_headers(),
        json={"question": "解释什么是动态规划"},
    )
    assert resp.status_code == 200
    events = [
        json.loads(line[5:].strip())
        for line in resp.text.splitlines()
        if line.startswith("data:")
    ]
    assert any(e["type"] == "delta" and e["text"] == "前半段回答" for e in events)
    assert any(e["type"] == "error" and e["code"] == "stream_interrupted" for e in events)
    assert all(e["type"] != "done" for e in events)
