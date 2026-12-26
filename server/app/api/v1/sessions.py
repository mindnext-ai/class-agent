from __future__ import annotations

from typing import Optional
from uuid import UUID

from fastapi import APIRouter, Depends, HTTPException, status
from pydantic import BaseModel, Field
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.database import get_db
from app.core.security import get_current_user_id
from app.models.entities import Session as LectureSession
from app.models.entities import SignalMarker, StudyNote, TranscriptSegment
from app.providers.registry import get_providers

router = APIRouter(prefix="/sessions", tags=["sessions"])


class SessionCreate(BaseModel):
    course_id: Optional[UUID] = None
    title: str = Field(default="未命名课堂", max_length=256)
    is_demo: bool = False


class UploadInitRequest(BaseModel):
    filename: str = "recording.m4a"
    content_type: str = "audio/mp4"


@router.get("")
async def list_sessions(
    course_id: Optional[UUID] = None,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = select(LectureSession).where(LectureSession.user_id == user_id)
    if course_id is not None:
        stmt = stmt.where(LectureSession.course_id == course_id)
    stmt = stmt.order_by(LectureSession.recorded_at.desc())
    rows = (await db.execute(stmt)).scalars().all()
    return [
        {
            "id": str(s.id),
            "course_id": str(s.course_id) if s.course_id else None,
            "title": s.title,
            "status": s.status,
            "is_demo": s.is_demo,
            "duration_ms": s.duration_ms,
            "pass1_done": s.pass1_done,
            "pass2_done": s.pass2_done,
            "recorded_at": s.recorded_at.isoformat() if s.recorded_at else None,
        }
        for s in rows
    ]


@router.post("", status_code=status.HTTP_201_CREATED)
async def create_session(
    payload: SessionCreate,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    record = LectureSession(
        user_id=user_id,
        course_id=payload.course_id,
        title=payload.title,
        is_demo=payload.is_demo,
        status="recording",
    )
    db.add(record)
    await db.commit()
    await db.refresh(record)
    return {"id": str(record.id), "status": record.status, "title": record.title}


@router.delete("/{session_id}", status_code=status.HTTP_204_NO_CONTENT)
async def delete_session(
    session_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(
        select(LectureSession).where(LectureSession.id == session_id, LectureSession.user_id == user_id)
    )
    record = result.scalar_one_or_none()
    if record is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found")
    if record.audio_oss_key:
        providers = get_providers()
        try:
            providers.storage.delete_object(record.audio_oss_key)
        except Exception:
            # Best-effort OSS cleanup; DB cascade still removes segments/vectors/notes.
            pass
    await db.delete(record)
    await db.commit()


@router.post("/{session_id}/upload-init")
async def init_upload(
    session_id: UUID,
    payload: UploadInitRequest,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(
        select(LectureSession).where(LectureSession.id == session_id, LectureSession.user_id == user_id)
    )
    record = result.scalar_one_or_none()
    if record is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found")
    object_key = f"users/{user_id}/sessions/{session_id}/{payload.filename}"
    record.audio_oss_key = object_key
    record.status = "uploading"
    await db.commit()
    providers = get_providers()
    put_url = ""
    if providers.storage.bucket_name and providers.storage.endpoint:
        put_url = providers.storage.create_presigned_put_url(object_key, payload.content_type)
    return {"session_id": str(session_id), "object_key": object_key, "upload_url": put_url}


@router.post("/{session_id}/finalize")
async def finalize_session(
    session_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(
        select(LectureSession).where(LectureSession.id == session_id, LectureSession.user_id == user_id)
    )
    record = result.scalar_one_or_none()
    if record is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found")
    record.pass1_done = True
    record.status = "processing"
    await db.commit()
    # TODO(Week 2): Enqueue Pass 2 Paraformer-v2 transcription + alignment + note generation.
    return {"session_id": str(session_id), "status": record.status}


@router.get("/{session_id}/status")
async def session_status(
    session_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(
        select(LectureSession).where(LectureSession.id == session_id, LectureSession.user_id == user_id)
    )
    record = result.scalar_one_or_none()
    if record is None:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Session not found")
    return {
        "session_id": str(record.id),
        "status": record.status,
        "pass1_done": record.pass1_done,
        "pass2_done": record.pass2_done,
        "error_message": record.error_message,
    }


@router.get("/{session_id}/transcript")
async def get_transcript(
    session_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = (
        select(TranscriptSegment)
        .where(TranscriptSegment.session_id == session_id, TranscriptSegment.user_id == user_id)
        .order_by(TranscriptSegment.start_ms.asc())
    )
    rows = (await db.execute(stmt)).scalars().all()
    return [
        {
            "id": str(r.id),
            "pass_type": r.pass_type,
            "seq": r.seq,
            "speaker_id": r.speaker_id,
            "start_ms": r.start_ms,
            "end_ms": r.end_ms,
            "raw_text": r.raw_text,
            "corrected_text": r.corrected_text,
            "confidence": r.confidence,
            "needs_review": r.needs_review,
            "is_user_edited": r.is_user_edited,
            "revision": r.revision,
        }
        for r in rows
    ]


@router.get("/{session_id}/markers")
async def get_markers(
    session_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    stmt = (
        select(SignalMarker)
        .where(SignalMarker.session_id == session_id, SignalMarker.user_id == user_id)
        .order_by(SignalMarker.start_ms.asc())
    )
    rows = (await db.execute(stmt)).scalars().all()
    return [
        {
            "id": str(m.id),
            "segment_id": str(m.segment_id) if m.segment_id else None,
            "start_ms": m.start_ms,
            "end_ms": m.end_ms,
            "signal_type": m.signal_type,
            "source": m.source,
            "summary": m.summary,
            "confidence": m.confidence,
            "status": m.status,
            "is_user_edited": m.is_user_edited,
        }
        for m in rows
    ]


@router.get("/{session_id}/notes")
async def get_notes(
    session_id: UUID,
    user_id: UUID = Depends(get_current_user_id),
    db: AsyncSession = Depends(get_db),
):
    result = await db.execute(
        select(StudyNote).where(StudyNote.session_id == session_id, StudyNote.user_id == user_id)
    )
    note = result.scalar_one_or_none()
    if note is None:
        return {"session_id": str(session_id), "status": "not_ready"}
    return {
        "session_id": str(note.session_id),
        "schema_version": note.schema_version,
        "outline": note.outline_json,
        "knowledge_points": note.knowledge_points_json,
        "highlights": note.highlights_json,
        "assignments": note.assignments_json,
        "exam_hints": note.exam_hints_json,
        "questions": note.questions_json,
        "unresolved": note.unresolved_json,
        "locked_sections": note.locked_sections,
        "revision": note.revision,
    }
