from __future__ import annotations

from fastapi.testclient import TestClient

from app.main import app


def test_agent_chat_fallback_uses_soul_and_memory() -> None:
    client = TestClient(app)
    resp = client.post(
        "/api/v1/agent/chat",
        headers={"Host": "localhost"},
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
    assert "阿远" in body["answer"]
    assert "20:00" in body["answer"]
    assert body["provider"] in ("local_fallback", "llm_fast", "llm_strong")
    if body["provider"] == "local_fallback":
        assert body["citation_label"] == "42:18"
