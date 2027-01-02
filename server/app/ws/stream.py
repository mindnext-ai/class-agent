from __future__ import annotations

import json
from uuid import UUID

from fastapi import APIRouter, HTTPException, Query, WebSocket, WebSocketDisconnect

from app.core.security import decode_access_token
from app.providers.base import ASRSegmentEvent
from app.providers.registry import get_providers

router = APIRouter()


@router.websocket("/ws/sessions/{session_id}/stream")
async def session_audio_stream(
    websocket: WebSocket,
    session_id: UUID,
    token: str = Query(...),
    last_seq: int = Query(default=0),
) -> None:
    """Realtime classroom audio streaming endpoint.

    Protocol:
      - Binary frames: raw 16kHz / 16bit / mono PCM (~100ms = 3200 bytes/frame).
      - JSON frames: `start`, `manual_marker`, `ping`, `stop`.
    """
    try:
        user_id = decode_access_token(token)
    except HTTPException:
        await websocket.close(code=4401)
        return

    await websocket.accept()
    await websocket.send_json(
        {
            "type": "error",
            "code": "stream_unavailable",
            "detail": "Realtime audio stream endpoint is not enabled",
        }
    )
    await websocket.close(code=4501)
    return
