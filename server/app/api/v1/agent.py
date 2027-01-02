from __future__ import annotations

from datetime import datetime, timezone
from typing import Optional
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.database import get_db
from app.core.security import get_current_user_id
from app.models.entities import AgentActionLog, Todo, UserAgentSettings

router = APIRouter(tags=["agent"])


class QaAskRequest(BaseModel):
    scope_type: str = Field(pattern="^(session|course)$")
    scope_id: UUID
    question: str = Field(min_length=1, max_length=1000)


class TodoCreate(BaseModel):
    title: str = Field(min_length=1, max_length=256)
    description: str = ""
    todo_type: str = "assignment"
    due_at: Optional[datetime] = None
    course_id: Optional[UUID] = None
    session_id: Optional[UUID] = None


class AgentSettingsPatch(BaseModel):
    enable_class_reminder: Optional[bool] = None
    reminder_lead_minutes: Optional[int] = None
    enable_daily_brief: Optional[bool] = None
    enable_auto_todo_prompt: Optional[bool] = None
    auto_calendar_write: Optional[bool] = None


@router.post("/qa/ask")
def ask_grounded_qa(
    payload: QaAskRequest,
    user_id: UUID = Depends(get_current_user_id),
):
    from app.services.rag_store import get_rag_store

    hits = get_rag_store().search(
        payload.question, user_id=str(user_id), scope_type=payload.scope_type,
        scope_id=str(payload.scope_id), top_k=5,
    )
    if not hits:
        return {
            "scope_type": payload.scope_type,
            "scope_id": str(payload.scope_id),
            "answer": "当前索引中暂未找到与该问题直接相关的课堂片段或笔记。",
            "citations": [],
            "has_grounding": False,
        }
    top_snippets = "\n".join(f"- [{h.citation_label}] {h.content}" for h in hits[:3])
    return {
        "scope_type": payload.scope_type,
        "scope_id": str(payload.scope_id),
        "answer": f"已从课程索引中检索到 {len(hits)} 条相关片段：\n{top_snippets}",
        "citations": [h.to_dict() for h in hits],
        "has_grounding": True,
    }


@router.get("/todos")
async def list_todos(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = select(Todo).where(Todo.user_id == user_id).order_by(Todo.due_at.asc().nullslast())
    rows = (await db.execute(stmt)).scalars().all()
    return [
        {
            "id": str(t.id),
            "title": t.title,
            "description": t.description,
            "todo_type": t.todo_type,
            "due_at": t.due_at.isoformat() if t.due_at else None,
            "status": t.status,
            "calendar_event_id": t.calendar_event_id,
        }
        for t in rows
    ]


@router.post("/todos", status_code=status.HTTP_201_CREATED)
async def create_todo(
    payload: TodoCreate,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    todo = Todo(
        user_id=user_id,
        course_id=payload.course_id,
        session_id=payload.session_id,
        title=payload.title,
        description=payload.description,
        todo_type=payload.todo_type,
        due_at=payload.due_at,
        status="active",
        is_user_edited=True,
    )
    db.add(todo)
    await db.commit()
    await db.refresh(todo)
    return {"id": str(todo.id), "title": todo.title, "status": todo.status}


@router.get("/agent/daily-brief")
async def get_daily_brief(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = select(Todo).where(Todo.user_id == user_id, Todo.status.in_(["pending_confirm", "active"]))
    todos = (await db.execute(stmt)).scalars().all()
    return {
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "today_courses": [],
        "upcoming_todos": [
            {"id": str(t.id), "title": t.title, "due_at": t.due_at.isoformat() if t.due_at else None}
            for t in todos[:5]
        ],
        "review_count": 0,
    }


@router.get("/agent/settings")
async def get_agent_settings(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    row = (
        await db.execute(select(UserAgentSettings).where(UserAgentSettings.user_id == user_id))
    ).scalar_one_or_none()
    if row is None:
        row = UserAgentSettings(user_id=user_id)
        db.add(row)
        await db.commit()
        await db.refresh(row)
    return {
        "enable_class_reminder": row.enable_class_reminder,
        "reminder_lead_minutes": row.reminder_lead_minutes,
        "enable_daily_brief": row.enable_daily_brief,
        "daily_brief_time": row.daily_brief_time.isoformat(),
        "enable_auto_todo_prompt": row.enable_auto_todo_prompt,
        "auto_calendar_write": row.auto_calendar_write,
    }


@router.patch("/agent/settings")
async def update_agent_settings(
    payload: AgentSettingsPatch,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    row = (
        await db.execute(select(UserAgentSettings).where(UserAgentSettings.user_id == user_id))
    ).scalar_one_or_none()
    if row is None:
        row = UserAgentSettings(user_id=user_id)
        db.add(row)
    for field, value in payload.model_dump(exclude_none=True).items():
        setattr(row, field, value)
    await db.commit()
    return {"status": "updated"}


@router.get("/agent/action-logs")
async def list_action_logs(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = (
        select(AgentActionLog)
        .where(AgentActionLog.user_id == user_id)
        .order_by(AgentActionLog.created_at.desc())
        .limit(50)
    )
    rows = (await db.execute(stmt)).scalars().all()
    return [
        {
            "id": str(log.id),
            "action_type": log.action_type,
            "target_type": log.target_type,
            "target_id": log.target_id,
            "payload_json": log.payload_json,
            "status": log.status,
            "undone_at": log.undone_at.isoformat() if log.undone_at else None,
            "created_at": log.created_at.isoformat() if log.created_at else None,
        }
        for log in rows
    ]


@router.post("/agent/action-logs/{log_id}/undo")
async def undo_action_log(
    log_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(
        select(AgentActionLog).where(AgentActionLog.id == log_id, AgentActionLog.user_id == user_id)
    )
    log = result.scalar_one_or_none()
    if log is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Action log not found")
    if log.status == "undone":
        return {"id": str(log.id), "status": log.status}
    if log.target_type == "todo":
        try:
            todo_id = UUID(str(log.target_id))
        except ValueError as exc:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="Invalid target todo identifier for undo",
            ) from exc
        todo_res = await db.execute(select(Todo).where(Todo.id == todo_id, Todo.user_id == user_id))
        todo = todo_res.scalar_one_or_none()
        if todo is None:
            raise HTTPException(
                status_code=status.HTTP_409_CONFLICT,
                detail="Target todo no longer exists",
            )
        todo.status = "undone"
    else:
        raise HTTPException(
            status_code=status.HTTP_501_NOT_IMPLEMENTED,
            detail="Undo is not supported for this action type",
        )
    log.status = "undone"
    log.undone_at = datetime.now(timezone.utc)
    await db.commit()
    return {"id": str(log.id), "status": log.status}
