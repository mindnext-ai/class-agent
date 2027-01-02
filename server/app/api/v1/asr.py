from __future__ import annotations

import asyncio
from uuid import UUID

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile
from starlette.concurrency import run_in_threadpool

from app.core.security import get_current_user_id
from app.providers.registry import get_providers

router = APIRouter(prefix="/asr", tags=["asr-offline"])
_ASR_SEMAPHORE = asyncio.Semaphore(2)


@router.get("/offline/status")
async def offline_asr_status() -> dict:
    local = get_providers().asr_local
    return {"ready": local.is_ready()}


@router.post("/offline/transcribe")
async def offline_asr_transcribe(
    file: UploadFile = File(...),
    hotwords: str = Form(default=""),
    use_default_glossary: bool = Form(default=True),
    _user_id: UUID = Depends(get_current_user_id),
) -> dict:
    local = get_providers().asr_local
    if not local.is_ready():
        raise HTTPException(
            status_code=503,
            detail="Offline ASR model is not installed. Run: python scripts/setup_offline_asr.py",
        )
    raw = await file.read()
    if not raw:
        raise HTTPException(status_code=400, detail="Uploaded audio file is empty.")
    if len(raw) > 50 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="Uploaded audio file exceeds 50 MB limit.")

    hw_list = [w.strip() for w in hotwords.split(",") if w.strip()] or None
    try:
        async with _ASR_SEMAPHORE:
            result = await run_in_threadpool(
                local.transcribe_wav_bytes,
                raw,
                hotwords=hw_list,
                use_default_glossary=use_default_glossary,
            )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=f"Invalid audio file: {exc}") from exc
    except Exception as exc:
        raise HTTPException(status_code=500, detail=f"Offline transcription failed: {exc}") from exc

    return result.to_dict()
