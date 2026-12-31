from __future__ import annotations

from pathlib import Path
from uuid import uuid4

from fastapi.testclient import TestClient

from app.core.security import create_access_token
from app.main import app
from app.services.rag_store import RagDocument, RagStore, tokenize_zh_hybrid


def test_tokenize_zh_hybrid_emits_cjk_bigrams_and_ascii():
    toks = tokenize_zh_hybrid("拉格朗日中值定理 TCP 拥塞控制 f'(ξ)")
    assert "拉格" in toks
    assert "中值" in toks
    assert "定理" in toks
    assert "tcp" in toks
    assert "拥塞" in toks


def test_rag_store_fts_recall_scope_and_rrf(tmp_path: Path):
    store = RagStore(db_path=tmp_path / "test_rag.db")
    docs = [
        RagDocument(
            doc_id="ds:kp:1",
            course_name="数据结构",
            source_kind="knowledge_point",
            title="红黑树插入与旋转",
            content="新插入节点默认为红，叔节点为红则变色上溢，叔节点为黑则旋转再变色。",
            citation_label="《数据结构》· 知识点",
            embedding=[1.0, 0.0, 0.0],
        ),
        RagDocument(
            doc_id="math:kp:1",
            course_name="高等数学 A",
            source_kind="knowledge_point",
            title="拉格朗日中值定理",
            content="闭区间连续、开区间可导，存在 ξ 使得 f'(ξ) = [f(b)-f(a)]/(b-a)。",
            citation_label="《高等数学 A》· 知识点",
            embedding=[0.0, 1.0, 0.0],
        ),
        RagDocument(
            doc_id="net:note:1",
            course_name="计算机网络",
            source_kind="note",
            title="TCP 拥塞窗口",
            content="慢启动阶段 cwnd 指数增长，超过 ssthresh 进入拥塞避免线性加 1。",
            citation_label="《计算机网络》· 笔记",
            embedding=[0.0, 0.0, 1.0],
        ),
    ]
    assert store.upsert_documents(docs, auto_embed=False) == 3

    # Exact STEM term recall via FTS5 BM25
    hits = store.search("拉格朗日中值定理怎么用", top_k=3)
    assert len(hits) >= 1
    assert hits[0].doc_id == "math:kp:1"

    # Course-scoped search filters cleanly
    scoped = store.search("定理", course_name="数据结构", top_k=3)
    assert all(h.course_name == "数据结构" for h in scoped)

    # Hybrid RRF fuses BM25 + vector similarity
    hybrid = store.search("红黑树", query_embedding=[0.95, 0.05, 0.0], top_k=3)
    assert hybrid[0].doc_id == "ds:kp:1"
    assert hybrid[0].bm25_rank is not None
    assert hybrid[0].vec_rank is not None

    # Grounding gate rejects completely unrelated query
    miss = store.search("今天中午食堂有什么麻辣烫", top_k=3)
    assert miss == []

    # Delete by prefix removes docs and FTS entries cleanly
    deleted = store.delete_by_prefix("net:")
    assert deleted == 1
    assert store.stats()["document_count"] == 2


def test_rag_http_endpoints_require_auth():
    client = TestClient(app, headers={"Host": "localhost"})
    assert client.get("/api/v1/rag/status").status_code == 401
    assert client.post("/api/v1/rag/upsert", json={"documents": []}).status_code == 401
    assert client.post("/api/v1/rag/search", json={"query": "test"}).status_code == 401


def test_rag_http_endpoints():
    token = create_access_token(uuid4())
    client = TestClient(app, headers={"Host": "localhost", "Authorization": f"Bearer {token}"})
    r_status = client.get("/api/v1/rag/status")
    assert r_status.status_code == 200
    assert r_status.json()["ready"] is True

    r_up = client.post(
        "/api/v1/rag/upsert",
        json={
            "replace_prefix": "pytest_tmp:",
            "documents": [
                {
                    "doc_id": "pytest_tmp:1",
                    "course_name": "测试课程",
                    "source_kind": "note",
                    "title": "Dijkstra 单源最短路径",
                    "content": "要求所有边权非负，使用优先队列优化时间复杂度 O(E log V)。",
                    "citation_label": "《测试课程》· 笔记",
                }
            ],
        },
    )
    assert r_up.status_code == 200
    assert r_up.json()["upserted"] == 1

    r_search = client.post(
        "/api/v1/rag/search",
        json={"query": "Dijkstra 最短路径", "course_name": "测试课程", "top_k": 3},
    )
    assert r_search.status_code == 200
    body = r_search.json()
    assert body["has_grounding"] is True
    assert body["hits"][0]["doc_id"] == "pytest_tmp:1"


def test_rag_multi_tenant_isolation():
    user_a = uuid4()
    user_b = uuid4()
    client_a = TestClient(
        app,
        headers={"Host": "localhost", "Authorization": f"Bearer {create_access_token(user_a)}"},
    )
    client_b = TestClient(
        app,
        headers={"Host": "localhost", "Authorization": f"Bearer {create_access_token(user_b)}"},
    )

    r_up = client_a.post(
        "/api/v1/rag/upsert",
        json={
            "replace_prefix": "iso:",
            "documents": [
                {
                    "doc_id": "iso:secret",
                    "course_name": "密码学",
                    "source_kind": "note",
                    "title": "私密课堂笔记",
                    "content": "零知识证明与同态加密仅属于用户A。",
                    "citation_label": "《密码学》· 笔记",
                }
            ],
        },
    )
    assert r_up.status_code == 200
    assert r_up.json()["stats"]["document_count"] == 1

    # User B cannot see User A's docs in status or search
    assert client_b.get("/api/v1/rag/status").json()["document_count"] == 0
    b_search = client_b.post("/api/v1/rag/search", json={"query": "零知识证明", "top_k": 5}).json()
    assert b_search["has_grounding"] is False
    assert b_search["hits"] == []

    # User B deleting the same prefix cannot affect User A's docs
    del_b = client_b.post("/api/v1/rag/upsert", json={"replace_prefix": "iso:", "documents": []}).json()
    assert del_b["deleted"] == 0
    a_search = client_a.post("/api/v1/rag/search", json={"query": "零知识证明", "top_k": 5}).json()
    assert a_search["has_grounding"] is True
    assert a_search["hits"][0]["doc_id"] == "iso:secret"
