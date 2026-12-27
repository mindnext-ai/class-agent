from __future__ import annotations

from typing import Optional
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.database import get_db
from app.core.security import get_current_user_id
from app.models.entities import AgentMemory, AgentSoul
from app.services.persona import compute_rapport_score

router = APIRouter(prefix="/agent", tags=["soul-memory"])


class SoulUpdate(BaseModel):
    agent_name: str = Field(min_length=1, max_length=64)
    user_call_name: str = Field(min_length=1, max_length=64)
    persona_preset: str = Field(pattern="^(warm_buddy|strict_senior|calm_mentor|sharp_coach)$")
    custom_prompt: str = Field(default="", max_length=2000)
    proactivity_level: str = Field(default="balanced", pattern="^(quiet|balanced|active)$")


class MemoryCreate(BaseModel):
    memory_type: str = Field(default="profile", pattern="^(profile|episodic|habit)$")
    content: str = Field(min_length=1, max_length=500)
    is_pinned: bool = True


class MemoryPatch(BaseModel):
    content: Optional[str] = Field(default=None, min_length=1, max_length=500)
    is_pinned: Optional[bool] = None


async def _get_or_create_soul(db: AsyncSession, user_id: UUID) -> AgentSoul:
    row = (await db.execute(select(AgentSoul).where(AgentSoul.user_id == user_id))).scalar_one_or_none()
    if row is None:
        row = AgentSoul(user_id=user_id)
        db.add(row)
        await db.commit()
        await db.refresh(row)
    return row


@router.get("/soul")
async def get_soul(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    soul = await _get_or_create_soul(db, user_id)
    return {
        "agent_name": soul.agent_name,
        "user_call_name": soul.user_call_name,
        "persona_preset": soul.persona_preset,
        "custom_prompt": soul.custom_prompt,
        "proactivity_level": soul.proactivity_level,
    }


@router.put("/soul")
async def update_soul(
    payload: SoulUpdate,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    soul = await _get_or_create_soul(db, user_id)
    soul.agent_name = payload.agent_name
    soul.user_call_name = payload.user_call_name
    soul.persona_preset = payload.persona_preset
    soul.custom_prompt = payload.custom_prompt
    soul.proactivity_level = payload.proactivity_level
    await db.commit()
    return {"status": "updated", "agent_name": soul.agent_name, "persona_preset": soul.persona_preset}


@router.get("/memories")
async def list_memories(
    memory_type: Optional[str] = None,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = select(AgentMemory).where(AgentMemory.user_id == user_id)
    if memory_type:
        stmt = stmt.where(AgentMemory.memory_type == memory_type)
    stmt = stmt.order_by(AgentMemory.is_pinned.desc(), AgentMemory.created_at.desc())
    rows = (await db.execute(stmt)).scalars().all()
    return [
        {
            "id": str(m.id),
            "memory_type": m.memory_type,
            "content": m.content,
            "source": m.source,
            "confidence": m.confidence,
            "hit_count": m.hit_count,
            "is_pinned": m.is_pinned,
            "is_user_edited": m.is_user_edited,
        }
        for m in rows
    ]


@router.post("/memories", status_code=status.HTTP_201_CREATED)
async def create_memory(
    payload: MemoryCreate,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    mem = AgentMemory(
        user_id=user_id,
        memory_type=payload.memory_type,
        content=payload.content.strip(),
        source="user",
        confidence=1.0,
        is_pinned=payload.is_pinned,
        is_user_edited=True,
    )
    db.add(mem)
    await db.commit()
    await db.refresh(mem)
    return {"id": str(mem.id), "memory_type": mem.memory_type, "content": mem.content}


@router.patch("/memories/{memory_id}")
async def update_memory(
    memory_id: UUID,
    payload: MemoryPatch,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    mem = (
        await db.execute(
            select(AgentMemory).where(AgentMemory.id == memory_id, AgentMemory.user_id == user_id)
        )
    ).scalar_one_or_none()
    if mem is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Memory not found")
    if payload.content is not None:
        mem.content = payload.content.strip()
        mem.is_user_edited = True
    if payload.is_pinned is not None:
        mem.is_pinned = payload.is_pinned
    await db.commit()
    return {"id": str(mem.id), "content": mem.content, "is_pinned": mem.is_pinned}


@router.delete("/memories/{memory_id}", status_code=status.HTTP_204_NO_CONTENT)
async def forget_memory(
    memory_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    mem = (
        await db.execute(
            select(AgentMemory).where(AgentMemory.id == memory_id, AgentMemory.user_id == user_id)
        )
    ).scalar_one_or_none()
    if mem is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Memory not found")
    await db.delete(mem)
    await db.commit()


@router.get("/rapport")
async def get_rapport(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    soul = await _get_or_create_soul(db, user_id)
    memories = (
        await db.execute(select(AgentMemory).where(AgentMemory.user_id == user_id))
    ).scalars().all()
    habit_count = sum(1 for m in memories if m.memory_type == "habit")
    return compute_rapport_score(
        total_memories=len(memories),
        habit_count=habit_count,
        accepted_count=soul.accepted_count,
        undone_count=soul.undone_count,
        dismissed_count=soul.dismissed_count,
    )
