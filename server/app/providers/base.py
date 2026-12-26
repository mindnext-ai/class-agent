from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Any, Awaitable, Callable, Optional


@dataclass(slots=True)
class ASRSegmentEvent:
    seq: int
    start_ms: int
    end_ms: int
    text: str
    is_final: bool
    speaker_id: Optional[str] = None
    confidence: Optional[float] = None
    word_timestamps: Optional[list[dict[str, Any]]] = None


class ASRStreamProvider(ABC):
    @abstractmethod
    async def open_stream(
        self,
        *,
        sample_rate: int,
        hotword_id: Optional[str],
        on_event: Callable[[ASRSegmentEvent], Awaitable[None]],
    ) -> Any:
        """Open a realtime streaming ASR session."""

    @abstractmethod
    async def send_audio(self, stream_handle: Any, pcm_chunk: bytes) -> None:
        """Push a raw 16kHz 16-bit mono PCM chunk."""

    @abstractmethod
    async def close_stream(self, stream_handle: Any) -> None:
        """Flush and close the streaming ASR session."""


class ASROfflineProvider(ABC):
    @abstractmethod
    async def submit_file_task(
        self,
        *,
        audio_url: str,
        hotword_id: Optional[str] = None,
    ) -> str:
        """Submit an async transcription job and return provider task ID."""

    @abstractmethod
    async def poll_file_task(self, task_id: str) -> dict[str, Any]:
        """Poll task status and normalized segments when completed."""


class HotwordProvider(ABC):
    @abstractmethod
    async def sync_hotwords(
        self,
        *,
        course_name: str,
        terms: list[str],
        existing_hotword_id: Optional[str] = None,
    ) -> str:
        """Create or update a course hotword vocabulary and return its ID."""


class LLMProvider(ABC):
    model_name: str

    @abstractmethod
    async def chat_text(
        self,
        *,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.2,
    ) -> str:
        """Return plain text completion."""

    @abstractmethod
    async def chat_json(
        self,
        *,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.1,
    ) -> dict[str, Any]:
        """Return parsed JSON object with repair retry support."""


class EmbeddingProvider(ABC):
    model_name: str
    dim: int

    @abstractmethod
    async def embed_texts(self, texts: list[str]) -> list[list[float]]:
        """Generate vector embeddings for a batch of texts."""


class StorageProvider(ABC):
    @abstractmethod
    def create_presigned_put_url(self, object_key: str, content_type: str = "application/octet-stream") -> str:
        """Generate a presigned PUT URL for client upload."""

    @abstractmethod
    def create_presigned_get_url(self, object_key: str, expires_sec: int = 21600) -> str:
        """Generate a presigned GET URL (default 6h for offline ASR fetch)."""

    @abstractmethod
    def delete_object(self, object_key: str) -> None:
        """Delete an object from storage."""
