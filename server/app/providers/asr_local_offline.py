from __future__ import annotations

import io
import re
import time
import uuid
import wave
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Optional

from app.providers.asr_hotwords import build_hotword_corrector
from app.providers.base import ASROfflineProvider

# Remove stray whitespace between adjacent CJK characters.
_CJK_SPACE_RE = re.compile(r"(?<=[\u4e00-\u9fff])\s+(?=[\u4e00-\u9fff])")
_MULTI_SPACE_RE = re.compile(r"\s{2,}")


@dataclass(slots=True)
class OfflineTranscriptionSegment:
    start_ms: int
    end_ms: int
    text: str


@dataclass(slots=True)
class OfflineTranscriptionResult:
    text: str
    segments: list[OfflineTranscriptionSegment] = field(default_factory=list)
    duration_sec: float = 0.0
    elapsed_sec: float = 0.0
    rtf: float = 0.0
    model_name: str = ""

    def to_dict(self) -> dict[str, Any]:
        return {
            "text": self.text,
            "segments": [
                {"start_ms": s.start_ms, "end_ms": s.end_ms, "text": s.text}
                for s in self.segments
            ],
            "duration_sec": round(self.duration_sec, 3),
            "elapsed_sec": round(self.elapsed_sec, 3),
            "rtf": round(self.rtf, 4),
            "model": self.model_name,
        }


def postprocess_zh_text(
    text: str,
    hotwords: Optional[list[str]] = None,
    *,
    use_default_glossary: bool = False,
) -> str:
    """Clean spacing between CJK characters and optionally restore domain STEM terms via Pinyin."""
    cleaned = text.strip()
    cleaned = _CJK_SPACE_RE.sub("", cleaned)
    cleaned = _MULTI_SPACE_RE.sub(" ", cleaned)
    if use_default_glossary or hotwords:
        corrector = build_hotword_corrector(
            extra_hotwords=hotwords,
            use_default_glossary=use_default_glossary,
        )
        if corrector is not None:
            cleaned = corrector.correct(cleaned)
    return cleaned


def load_audio_mono_16k(source: str | Path | bytes) -> tuple[Any, int]:
    """Load WAV (or soundfile-supported audio bytes/path) as float32 mono 16kHz numpy array."""
    import numpy as np

    target_sr = 16000
    samples: Any = None
    orig_sr = target_sr

    def _try_stdlib_wave(buf: io.BytesIO | str | Path) -> tuple[Any, int]:
        with wave.open(buf if isinstance(buf, io.BytesIO) else str(buf), "rb") as wf:
            n_channels = wf.getnchannels()
            sampwidth = wf.getsampwidth()
            orig_rate = wf.getframerate()
            raw = wf.readframes(wf.getnframes())
        if sampwidth == 2:
            arr = np.frombuffer(raw, dtype=np.int16).astype(np.float32) / 32768.0
        elif sampwidth == 4:
            arr = np.frombuffer(raw, dtype=np.int32).astype(np.float32) / 2147483648.0
        elif sampwidth == 1:
            arr = (np.frombuffer(raw, dtype=np.uint8).astype(np.float32) - 128.0) / 128.0
        else:
            raise ValueError(f"Unsupported PCM sample width: {sampwidth}")
        if n_channels > 1:
            arr = arr.reshape(-1, n_channels).mean(axis=1)
        return arr, orig_rate

    try:
        if isinstance(source, (bytes, bytearray)):
            samples, orig_sr = _try_stdlib_wave(io.BytesIO(source))
        else:
            samples, orig_sr = _try_stdlib_wave(source)
    except Exception:
        import soundfile as sf

        if isinstance(source, (bytes, bytearray)):
            arr, orig_sr = sf.read(io.BytesIO(source), dtype="float32", always_2d=False)
        else:
            arr, orig_sr = sf.read(str(source), dtype="float32", always_2d=False)
        arr = np.asarray(arr, dtype=np.float32)
        if arr.ndim > 1:
            arr = arr.mean(axis=1)
        samples = arr

    if samples is None or samples.size == 0:
        raise ValueError("Audio contains no samples")

    if orig_sr != target_sr:
        new_len = max(1, int(round(samples.shape[0] * target_sr / float(orig_sr))))
        x_old = np.linspace(0.0, 1.0, num=samples.shape[0], endpoint=False)
        x_new = np.linspace(0.0, 1.0, num=new_len, endpoint=False)
        samples = np.interp(x_new, x_old, samples).astype(np.float32)

    samples = np.clip(samples.astype(np.float32, copy=False), -1.0, 1.0)
    return samples, target_sr


def split_long_audio(
    samples: Any,
    sample_rate: int = 16000,
    max_chunk_sec: float = 25.0,
) -> list[tuple[int, int, Any]]:
    """Split long audio near low-energy silence boundaries to preserve timestamps & bound memory."""
    import numpy as np

    total = int(samples.shape[0])
    max_len = int(max_chunk_sec * sample_rate)
    if total <= max_len:
        return [(0, total, samples)]

    min_len = int(5.0 * sample_rate)
    win = max(1, int(0.05 * sample_rate))  # 50ms energy window
    chunks: list[tuple[int, int, Any]] = []
    pos = 0

    while pos < total:
        if total - pos <= max_len:
            chunks.append((pos, total, samples[pos:total]))
            break
        search_start = pos + min_len
        search_end = min(total, pos + max_len)
        window_slice = samples[search_start:search_end]
        n_frames = window_slice.shape[0] // win
        if n_frames <= 1:
            split_at = search_end
        else:
            framed = window_slice[: n_frames * win].reshape(n_frames, win)
            rms = np.sqrt(np.mean(framed * framed, axis=1))
            tail_start = int(n_frames * 0.4)
            best_idx = tail_start + int(np.argmin(rms[tail_start:]))
            split_at = search_start + best_idx * win + win // 2
        chunks.append((pos, split_at, samples[pos:split_at]))
        pos = split_at

    return chunks


class LocalOfflineASRProvider(ASROfflineProvider):
    """100% local offline Chinese/English ASR backed by sherpa-onnx.

    Auto-detects FireRedASR2-CTC (2026 SOTA), SenseVoice, and FunASR Paraformer-zh models.
    Includes conservative Pinyin-based STEM term restoration (configurable per request).
    """

    def __init__(
        self,
        *,
        model_dir: str | Path,
        num_threads: int = 4,
        use_int8: bool = True,
        provider: str = "cpu",
        engine_type: str = "auto",
    ) -> None:
        self.model_dir = Path(model_dir)
        self.num_threads = num_threads
        self.use_int8 = use_int8
        self.provider = provider
        self.engine_type = engine_type
        self._recognizer: Any = None
        self._model_file: Optional[Path] = None
        self._tasks: dict[str, dict[str, Any]] = {}

    def detect_engine(self) -> str:
        if self.engine_type != "auto":
            return self.engine_type
        name = self.model_dir.name.lower()
        if "fire-red" in name or "firered" in name:
            return "fire_red_asr_ctc"
        if "sense-voice" in name or "sensevoice" in name:
            return "sense_voice"
        return "paraformer"

    def engine_label(self) -> str:
        eng = self.detect_engine()
        return {
            "fire_red_asr_ctc": "sherpa-onnx-fire-red-asr2-ctc",
            "sense_voice": "sherpa-onnx-sense-voice",
            "paraformer": "sherpa-onnx-paraformer-zh",
        }.get(eng, f"sherpa-onnx-{eng}")

    def resolve_model_file(self) -> Optional[Path]:
        if not self.model_dir.exists():
            return None
        preferred = ["model.int8.onnx", "model.onnx"] if self.use_int8 else ["model.onnx", "model.int8.onnx"]
        for name in preferred:
            c = self.model_dir / name
            if c.exists():
                return c
        # Fallback: pick any single *.onnx model file
        onnx_files = sorted(self.model_dir.glob("*.onnx"))
        if onnx_files:
            if self.use_int8:
                int8 = [f for f in onnx_files if "int8" in f.name.lower()]
                if int8:
                    return int8[0]
            return onnx_files[0]
        return None

    def is_ready(self) -> bool:
        tokens = self.model_dir / "tokens.txt"
        return tokens.exists() and self.resolve_model_file() is not None

    def model_label(self) -> str:
        mf = self.resolve_model_file()
        precision = mf.name if mf else ("model.int8.onnx" if self.use_int8 else "model.onnx")
        return f"sherpa-onnx/{self.model_dir.name}/{precision}"

    def _ensure_recognizer(self) -> Any:
        if self._recognizer is not None:
            return self._recognizer
        if not self.is_ready():
            raise FileNotFoundError(
                f"Offline ASR model not found in {self.model_dir}. "
                "Run: python scripts/setup_offline_asr.py"
            )
        import sherpa_onnx

        model_file = self.resolve_model_file()
        assert model_file is not None
        tokens_file = self.model_dir / "tokens.txt"
        self._model_file = model_file
        eng = self.detect_engine()

        if eng == "fire_red_asr_ctc":
            self._recognizer = sherpa_onnx.OfflineRecognizer.from_fire_red_asr_ctc(
                model=str(model_file),
                tokens=str(tokens_file),
                num_threads=self.num_threads,
                decoding_method="greedy_search",
                provider=self.provider,
            )
        elif eng == "sense_voice":
            self._recognizer = sherpa_onnx.OfflineRecognizer.from_sense_voice(
                model=str(model_file),
                tokens=str(tokens_file),
                num_threads=self.num_threads,
                sample_rate=16000,
                feature_dim=80,
                decoding_method="greedy_search",
                provider=self.provider,
                language="zh",
                use_itn=False,
            )
        else:
            self._recognizer = sherpa_onnx.OfflineRecognizer.from_paraformer(
                paraformer=str(model_file),
                tokens=str(tokens_file),
                num_threads=self.num_threads,
                sample_rate=16000,
                feature_dim=80,
                decoding_method="greedy_search",
                provider=self.provider,
            )
        return self._recognizer

    def _transcribe_samples(
        self,
        samples: Any,
        sample_rate: int = 16000,
        hotwords: Optional[list[str]] = None,
        *,
        use_default_glossary: bool = True,
    ) -> OfflineTranscriptionResult:
        recognizer = self._ensure_recognizer()
        duration_sec = float(samples.shape[0]) / float(sample_rate)
        t0 = time.perf_counter()

        chunks = split_long_audio(samples, sample_rate=sample_rate)
        segments: list[OfflineTranscriptionSegment] = []
        texts: list[str] = []

        for start_s, end_s, chunk in chunks:
            stream = recognizer.create_stream()
            stream.accept_waveform(sample_rate, chunk)
            recognizer.decode_stream(stream)
            seg_text = postprocess_zh_text(
                stream.result.text,
                hotwords=hotwords,
                use_default_glossary=use_default_glossary,
            )
            if seg_text:
                texts.append(seg_text)
                segments.append(
                    OfflineTranscriptionSegment(
                        start_ms=int(round(start_s * 1000.0 / sample_rate)),
                        end_ms=int(round(end_s * 1000.0 / sample_rate)),
                        text=seg_text,
                    )
                )

        elapsed_sec = time.perf_counter() - t0
        full_text = postprocess_zh_text(
            "".join(texts),
            hotwords=hotwords,
            use_default_glossary=use_default_glossary,
        )
        rtf = elapsed_sec / duration_sec if duration_sec > 0 else 0.0
        return OfflineTranscriptionResult(
            text=full_text,
            segments=segments,
            duration_sec=duration_sec,
            elapsed_sec=elapsed_sec,
            rtf=rtf,
            model_name=self.model_label(),
        )

    def transcribe_file(
        self,
        audio_path: str | Path,
        hotwords: Optional[list[str]] = None,
        *,
        use_default_glossary: bool = True,
    ) -> OfflineTranscriptionResult:
        samples, sr = load_audio_mono_16k(Path(audio_path))
        return self._transcribe_samples(
            samples,
            sample_rate=sr,
            hotwords=hotwords,
            use_default_glossary=use_default_glossary,
        )

    def transcribe_wav_bytes(
        self,
        wav_bytes: bytes,
        hotwords: Optional[list[str]] = None,
        *,
        use_default_glossary: bool = True,
    ) -> OfflineTranscriptionResult:
        samples, sr = load_audio_mono_16k(wav_bytes)
        return self._transcribe_samples(
            samples,
            sample_rate=sr,
            hotwords=hotwords,
            use_default_glossary=use_default_glossary,
        )

    async def submit_file_task(
        self,
        *,
        audio_url: str,
        hotword_id: Optional[str] = None,
    ) -> str:
        task_id = f"local-{uuid.uuid4().hex[:12]}"
        path = Path(audio_url.removeprefix("file://"))
        if not path.exists():
            self._tasks[task_id] = {"status": "failed", "error": f"File not found: {path}"}
            return task_id
        hw = [hotword_id] if hotword_id else None
        result = self.transcribe_file(path, hotwords=hw)
        self._tasks[task_id] = {"status": "succeeded", "result": result.to_dict()}
        return task_id

    async def poll_file_task(self, task_id: str) -> dict[str, Any]:
        return self._tasks.get(task_id, {"status": "not_found", "task_id": task_id})
