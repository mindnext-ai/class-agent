from __future__ import annotations

from typing import Any, Awaitable, Callable, Optional

from app.providers.base import (
    ASROfflineProvider,
    ASRSegmentEvent,
    ASRStreamProvider,
    HotwordProvider,
)


class DashScopeASRProvider(ASRStreamProvider, ASROfflineProvider, HotwordProvider):
    """Adapter for Alibaba Cloud Bailian / DashScope Paraformer (realtime + v2 offline + hotwords).

    Concrete SDK calls are wired in Week 1 live-link integration; interfaces and
    normalized output contracts are locked here so callers never import dashscope directly.
    """

    def __init__(
        self,
        *,
        api_key: str,
        realtime_model: str = "paraformer-realtime-v2",
        offline_model: str = "paraformer-v2",
    ) -> None:
        self.api_key = api_key
        self.realtime_model = realtime_model
        self.offline_model = offline_model

    async def open_stream(
        self,
        *,
        sample_rate: int,
        hotword_id: Optional[str],
        on_event: Callable[[ASRSegmentEvent], Awaitable[None]],
    ) -> dict[str, Any]:
        return {
            "sample_rate": sample_rate,
            "hotword_id": hotword_id,
            "model": self.realtime_model,
            "on_event": on_event,
            "active": True,
        }

    async def send_audio(self, stream_handle: Any, pcm_chunk: bytes) -> None:
        if not self.api_key:
            return
        # TODO(Week 1): Forward PCM chunk to dashscope Recognition stream.
        _ = (stream_handle, pcm_chunk)

    async def close_stream(self, stream_handle: Any) -> None:
        if isinstance(stream_handle, dict):
            stream_handle["active"] = False

    async def submit_file_task(
        self,
        *,
        audio_url: str,
        hotword_id: Optional[str] = None,
    ) -> str:
        if not self.api_key:
            raise RuntimeError("DashScope ASR_API_KEY is not configured")
        # TODO(Week 2): Call dashscope.audio.asr.Transcription.async_call with
        # diarization_enabled=True and vocabulary_id=hotword_id.
        raise NotImplementedError("Wire DashScope async transcription in Week 2")

    async def poll_file_task(self, task_id: str) -> dict[str, Any]:
        if not self.api_key:
            raise RuntimeError("DashScope ASR_API_KEY is not configured")
        raise NotImplementedError(f"Wire DashScope poll for task_id={task_id} in Week 2")

    async def sync_hotwords(
        self,
        *,
        course_name: str,
        terms: list[str],
        existing_hotword_id: Optional[str] = None,
    ) -> str:
        if not self.api_key:
            raise RuntimeError("DashScope ASR_API_KEY is not configured")
        # TODO(Week 3): Call DashScope VocabularyService create/update.
        _ = (course_name, terms)
        return existing_hotword_id or "pending-hotword-vocab"
