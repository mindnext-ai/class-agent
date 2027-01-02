from __future__ import annotations

from typing import Optional
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from app.core.security import get_current_user_id
from app.services.rag_store import RagDocument, StaleSnapshot, get_rag_store

router = APIRouter(prefix="/rag", tags=["rag"])


class RagDocInput(BaseModel):
    doc_id: str = Field(min_length=1, max_length=200)
    course_name: str = Field(default="", max_length=128)
    source_kind: str = Field(default="note", max_length=32)
    title: str = Field(default="", max_length=256)
    content: str = Field(min_length=1, max_length=8000)
    citation_label: str = Field(default="", max_length=256)
    scope_type: str = Field(default="course", max_length=32)
    scope_id: str = Field(default="", max_length=128)


class RagUpsertRequest(BaseModel):
    documents: list[RagDocInput] = Field(default_factory=list, max_length=200)
    replace_prefix: Optional[str] = Field(default=None, min_length=1, max_length=128)
    replace_revision: Optional[int] = Field(default=None, ge=1, le=2**63 - 1)
    batch_id: Optional[str] = Field(default=None, min_length=1, max_length=64)
    batch_index: int = Field(default=0, ge=0, le=49)
    batch_total: int = Field(default=1, ge=1, le=50)


class RagSearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=1000)
    course_name: Optional[str] = Field(default=None, max_length=128)
    top_k: int = Field(default=5, ge=1, le=20)


@router.get("/status")
async def rag_status(user_id: UUID = Depends(get_current_user_id)) -> dict:
    return get_rag_store().stats(user_id=str(user_id))


@router.post("/upsert")
def rag_upsert(
    payload: RagUpsertRequest,
    user_id: UUID = Depends(get_current_user_id),
) -> dict:
    store = get_rag_store()
    owner = str(user_id)
    docs = [
        RagDocument(
            doc_id=d.doc_id,
            course_name=d.course_name,
            source_kind=d.source_kind,
            title=d.title,
            content=d.content,
            citation_label=d.citation_label,
            scope_type=d.scope_type,
            scope_id=d.scope_id,
        )
        for d in payload.documents
    ]
    try:
        upserted, deleted, committed = store.stage_and_commit_batch(
            docs,
            user_id=owner,
            replace_prefix=payload.replace_prefix,
            replace_revision=payload.replace_revision,
            batch_id=payload.batch_id,
            batch_index=payload.batch_index,
            batch_total=payload.batch_total,
        )
    except StaleSnapshot as exc:
        raise HTTPException(status_code=409, detail=str(exc)) from exc
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc) or "Invalid document collection") from exc
    return {
        "upserted": upserted,
        "deleted": deleted,
        "committed": committed,
        "stats": store.stats(user_id=owner),
    }


@router.post("/search")
def rag_search(
    payload: RagSearchRequest,
    user_id: UUID = Depends(get_current_user_id),
) -> dict:
    store = get_rag_store()
    hits = store.search(
        payload.query,
        user_id=str(user_id),
        course_name=payload.course_name,
        top_k=payload.top_k,
    )
    return {
        "query": payload.query,
        "course_name": payload.course_name,
        "has_grounding": len(hits) > 0,
        "hits": [h.to_dict() for h in hits],
    }
