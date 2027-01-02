"""Integration regressions for the actual auth endpoints, not synthetic distinct subjects."""
from types import SimpleNamespace
from unittest.mock import AsyncMock
from uuid import uuid4

import httpx
import pytest
from jose import jwt
from sqlalchemy.ext.asyncio import async_sessionmaker, create_async_engine

from app.api.v1 import chat, rag
from app.core.config import get_settings
from app.core.database import get_db
from app.core.security import create_access_token, hash_password
from app.main import app
from app.models.entities import User, UserAgentSettings
from app.services.rag_store import RagStore


@pytest.fixture
async def client(tmp_path, monkeypatch):
    # Exercise actual SQLAlchemy user inserts/lookups; unrelated pgvector models
    # are outside this API fixture. No external database or model is contacted.
    engine = create_async_engine("sqlite+aiosqlite://")
    async with engine.begin() as conn:
        await conn.run_sync(User.__table__.create)
        await conn.run_sync(UserAgentSettings.__table__.create)
    factory = async_sessionmaker(engine, expire_on_commit=False)
    async with factory() as db:
        db.add(User(username="demo_student", password_hash=hash_password("retired-example"), is_demo=True))
        await db.commit()

    async def sessions():
        async with factory() as db:
            yield db

    settings = SimpleNamespace(embedding_base_url="", embedding_api_key="", embedding_model="test")
    store = RagStore(tmp_path / "rag.db", settings=settings)
    monkeypatch.setattr(rag, "get_rag_store", lambda: store)
    monkeypatch.setitem(app.dependency_overrides, get_db, sessions)
    try:
        transport = httpx.ASGITransport(app=app)
        async with httpx.AsyncClient(transport=transport, base_url="http://localhost/api/v1/") as http:
            yield http
    finally:
        store.close()
        await engine.dispose()


async def test_p0_01_two_new_installations_and_restart(client):
    async def open_guest(creds):
        login = await client.post("auth/login", json=creds)
        if login.status_code == 401:
            login = await client.post("auth/register", json=creds)
        assert login.status_code in (200, 201)
        body = login.json()
        assert not body["is_demo"]
        return body["user_id"], {"Authorization": f"Bearer {body['access_token']}"}

    a, b = [{"username": f"student-{uuid4()}", "password": uuid4().hex} for _ in range(2)]
    owner_a, ha = await open_guest(a)
    owner_b, hb = await open_guest(b)
    assert owner_a != owner_b
    first = {
        "replace_prefix": "hub:", "replace_revision": 1,
        "documents": [{"doc_id": "hub:1", "content": "apple"}],
    }
    empty = dict(first, documents=[])
    assert (await client.post("rag/upsert", headers=ha, json=first)).status_code == 200
    assert (await client.post("rag/upsert", headers=hb, json=empty)).json()["deleted"] == 0
    assert not (await client.post("rag/search", headers=hb, json={"query": "apple"})).json()["hits"]
    owner_after_restart, ha = await open_guest(a)
    assert owner_after_restart == owner_a
    assert (await client.post("rag/upsert", headers=ha, json=empty)).status_code == 409
    hits = (await client.post("rag/search", headers=ha, json={"query": "apple"})).json()["hits"]
    assert [h["doc_id"] for h in hits] == ["hub:1"]


async def test_p0_01_closed_demo_and_retired_session_generation(client):
    assert (await client.post("auth/demo-login")).status_code == 410
    demo = {"username": "demo_student", "password": "retired-example"}
    assert (await client.post("auth/login", json=demo)).status_code == 401
    assert (await client.post("auth/register", json=demo)).status_code == 409
    settings = get_settings()
    legacy = jwt.encode(
        {"sub": str(uuid4()), "exp": 4102444800},
        settings.jwt_secret_key, algorithm=settings.jwt_algorithm,
    )
    assert (await client.get("rag/status", headers={"Authorization": f"Bearer {legacy}"})).status_code == 401


async def test_authenticated_plan_is_a_proposal_only(client, monkeypatch):
    request = {"instructions": "按候选排序", "snapshot": "候选=[summarize_recording, generate_quiz]"}
    headers = {"Authorization": f"Bearer {create_access_token(uuid4())}"}
    assert (await client.post("agent/plan", json=request)).status_code == 401
    settings = SimpleNamespace(llm_strong_base_url="", llm_strong_api_key="")
    monkeypatch.setattr(chat, "get_settings", lambda: settings)
    assert (await client.post("agent/plan", json=request, headers=headers)).status_code == 503
    settings.llm_strong_base_url = "https://model.example.test"
    settings.llm_strong_api_key = "offline-fixture"
    plan = {"goals": [{
        "type": "ORGANIZE", "title": "归档", "reason": "录音结束",
        "steps": [{"tool": "summarize_recording", "params": {}}, {"tool": "generate_quiz", "params": {}}],
    }]}
    llm = SimpleNamespace(chat_json=AsyncMock(return_value=plan))
    monkeypatch.setattr(chat, "get_providers", lambda: SimpleNamespace(llm_strong=llm))
    response = await client.post("agent/plan", json=request, headers=headers)
    assert response.status_code == 200
    assert response.json() == plan
    assert request["instructions"] not in llm.chat_json.await_args.kwargs["system_prompt"]
    plan["goals"][0]["steps"][0]["tool"] = "delete_data"
    assert (await client.post("agent/plan", json=request, headers=headers)).status_code == 502
