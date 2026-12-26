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
    providers = get_providers()
    stream_handle = None
    seq = last_seq

    async def on_asr_event(event: ASRSegmentEvent) -> None:
        nonlocal seq
        seq += 1
        await websocket.send_json(
            {
                "type": "subtitle",
                "seq": seq,
                "is_final": event.is_final,
                "start_ms": event.start_ms,
                "end_ms": event.end_ms,
                "text": event.text,
            }
        )

    await websocket.send_json(
        {
            "type": "ready",
            "session_id": str(session_id),
            "user_id": user_id,
            "resumed_from_seq": last_seq,
        }
    )

    try:
        while True:
            message = await websocket.receive()
            if message.get("type") == "websocket.disconnect":
                break
            if "bytes" in message and message["bytes"] is not None:
                if stream_handle is not None:
                    await providers.asr.send_audio(stream_handle, message["bytes"])
                continue
            raw_text = message.get("text")
            if not raw_text:
                continue
            payload = json.loads(raw_text)
            msg_type = payload.get("type")

            if msg_type == "start":
                stream_handle = await providers.asr.open_stream(
                    sample_rate=int(payload.get("sample_rate", 16000)),
                    hotword_id=payload.get("hotword_id"),
                    on_event=on_asr_event,
                )
            elif msg_type == "manual_marker":
                seq += 1
                await websocket.send_json(
                    {
                        "type": "marker_ack",
                        "seq": seq,
                        "client_id": payload.get("client_id"),
                        "signal_type": payload.get("signal_type", "important"),
                        "offset_ms": payload.get("offset_ms", 0),
                        "status": "saved",
                    }
                )
            elif msg_type == "ping":
                await websocket.send_json({"type": "pong", "offset_ms": payload.get("offset_ms", 0)})
            elif msg_type == "stop":
                break
    except WebSocketDisconnect:
        pass
    finally:
        if stream_handle is not None:
            await providers.asr.close_stream(stream_handle)
