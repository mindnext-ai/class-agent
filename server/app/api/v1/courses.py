from __future__ import annotations

from typing import Any
from uuid import UUID

from fastapi import APIRouter, Depends, File, HTTPException, UploadFile, status
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.database import get_db
from app.core.security import get_current_user_id
from app.models.entities import Course
from app.providers.registry import get_providers

router = APIRouter(prefix="/courses", tags=["courses"])


class CourseCreate(BaseModel):
    name: str = Field(min_length=1, max_length=200)
    teacher_name: str = ""
    location: str = ""
    semester: str = ""
    schedule_json: list[dict[str, Any]] = Field(default_factory=list)
    hotwords_json: list[str] = Field(default_factory=list)


class HotwordsUpdate(BaseModel):
    terms: list[str] = Field(default_factory=list)


class HotwordExtractRequest(BaseModel):
    text: str = Field(min_length=1)


@router.get("")
async def list_courses(
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(select(Course).where(Course.user_id == user_id))
    courses = result.scalars().all()
    return [
        {
            "id": str(c.id),
            "name": c.name,
            "teacher_name": c.teacher_name,
            "location": c.location,
            "semester": c.semester,
            "schedule_json": c.schedule_json,
            "hotwords_json": c.hotwords_json,
            "dashscope_hotword_id": c.dashscope_hotword_id,
        }
        for c in courses
    ]


@router.post("", status_code=status.HTTP_201_CREATED)
async def create_course(
    payload: CourseCreate,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    course = Course(
        user_id=user_id,
        name=payload.name,
        teacher_name=payload.teacher_name,
        location=payload.location,
        semester=payload.semester,
        schedule_json=payload.schedule_json,
        hotwords_json=payload.hotwords_json,
    )
    db.add(course)
    await db.commit()
    await db.refresh(course)
    return {"id": str(course.id), "name": course.name}


@router.post("/import-ics")
async def import_ics(
    file: UploadFile = File(...),
    user_id: UUID = Depends(get_current_user_id),
):
    # TODO(Week 2): Parse .ics VEVENT entries via icalendar and upsert courses/schedule_json.
    raw = await file.read()
    return {
        "status": "accepted",
        "user_id": str(user_id),
        "filename": file.filename,
        "bytes": len(raw),
        "imported_count": 0,
    }


@router.post("/{course_id}/hotwords/extract")
async def extract_hotwords(
    course_id: UUID,
    payload: HotwordExtractRequest,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(select(Course).where(Course.id == course_id, Course.user_id == user_id))
    course = result.scalar_one_or_none()
    if course is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Course not found")
    # TODO(Week 3): Extract domain terms from PDF/text via LLM_FAST.
    _ = payload
    return {"course_id": str(course_id), "candidates": []}


@router.put("/{course_id}/hotwords")
async def update_hotwords(
    course_id: UUID,
    payload: HotwordsUpdate,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(select(Course).where(Course.id == course_id, Course.user_id == user_id))
    course = result.scalar_one_or_none()
    if course is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Course not found")
    cleaned = [t.strip() for t in payload.terms if t.strip()]
    course.hotwords_json = cleaned
    providers = get_providers()
    if providers.asr.api_key:
        course.dashscope_hotword_id = await providers.asr.sync_hotwords(
            course_name=course.name,
            terms=cleaned,
            existing_hotword_id=course.dashscope_hotword_id,
        )
    await db.commit()
    return {
        "course_id": str(course.id),
        "hotwords": course.hotwords_json,
        "dashscope_hotword_id": course.dashscope_hotword_id,
    }
