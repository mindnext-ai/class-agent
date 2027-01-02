from __future__ import annotations

import asyncio
import io
from uuid import uuid4
import wave

import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.core.security import create_access_token
from app.main import app
from app.providers.asr_hotwords import (
    DEFAULT_UNIVERSITY_STEM_GLOSSARY,
    PinyinHotwordCorrector,
    get_default_hotword_corrector,
)
from app.providers.asr_local_offline import (
    load_audio_mono_16k,
    postprocess_zh_text,
    split_long_audio,
)
from app.providers.asr_metrics import (
    compute_zh_cer,
    levenshtein_distance,
    normalize_zh_for_cer,
)
from app.providers.registry import get_providers

AUTH_HEADERS = {"Host": "localhost"}


def test_normalize_and_levenshtein() -> None:
    assert normalize_zh_for_cer("拉格朗日，中值定理！") == "拉格朗日中值定理"
    assert normalize_zh_for_cer("  红黑树\n时间复杂度：O(n log n)。 ") == "红黑树时间复杂度onlogn"
    assert levenshtein_distance("abc", "abc") == 0
    assert levenshtein_distance("今天天气真好", "今天天气正好") == 1
    m = compute_zh_cer("今天天气真好", "今天天气真好")
    assert m["cer"] == 0.0
    assert m["accuracy_pct"] == 100.0


def test_postprocess_zh_text_strips_cjk_spaces() -> None:
    assert postprocess_zh_text("拉 格 朗 日 中 值 定 理") == "拉格朗日中值定理"
    assert postprocess_zh_text("使用 Python 编写") == "使用 Python 编写"


def test_pinyin_hotword_corrector_stem_and_no_false_positives() -> None:
    corrector = get_default_hotword_corrector()
    assert len(DEFAULT_UNIVERSITY_STEM_GLOSSARY) >= 80
    # Exact toneless Pinyin academic homophone restorations
    assert corrector.correct("使用落臂打法则求极限") == "使用洛必达法则求极限"
    assert corrector.correct("拥色控制中的慢启动阶段会增大拥色窗口") == "拥塞控制中的慢启动阶段会增大拥塞窗口"
    assert corrector.correct("哈希表可以通过练地址法来解决冲突") == "哈希表可以通过链地址法来解决冲突"
    assert corrector.correct("单元最短路径算法") == "单源最短路径算法"
    assert corrector.correct("贝叶思定理用于更新后验概率") == "贝叶斯定理用于更新后验概率"
    # Everyday false-positive traps MUST stay untouched (even without comma!)
    assert corrector.correct("这个方法非常有效面积也很大") == "这个方法非常有效面积也很大"
    assert corrector.correct("这个方法非常有效，面积也很大。") == "这个方法非常有效，面积也很大。"
    assert corrector.correct("今天下午去图书馆借了两本历史小说。") == "今天下午去图书馆借了两本历史小说。"
    # Custom per-course hotword support
    custom = PinyinHotwordCorrector(["欧拉公式"])
    assert custom.correct("我们学习欧拉公事") == "我们学习欧拉公式"


def test_load_audio_stereo_resample_and_split() -> None:
    sr = 48000
    t = np.linspace(0.0, 1.0, sr, endpoint=False, dtype=np.float32)
    sine = (np.sin(2.0 * np.pi * 440.0 * t) * 16000.0).astype(np.int16)
    stereo = np.stack([sine, sine], axis=1).reshape(-1)
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(sr)
        wf.writeframes(stereo.tobytes())
    samples, out_sr = load_audio_mono_16k(buf.getvalue())
    assert out_sr == 16000
    assert samples.ndim == 1
    assert 15990 <= samples.shape[0] <= 16010

    seg_loud = np.ones(16000 * 14, dtype=np.float32) * 0.2
    seg_quiet = np.zeros(16000 * 2, dtype=np.float32)
    long_audio = np.concatenate([seg_loud, seg_quiet, seg_loud])
    chunks = split_long_audio(long_audio, sample_rate=16000, max_chunk_sec=20.0)
    assert len(chunks) == 2
    assert chunks[0][0] == 0
    assert chunks[-1][1] == long_audio.shape[0]
    assert 14 * 16000 <= chunks[0][1] <= 16 * 16000


@pytest.mark.parametrize("ready", [True, False])
def test_offline_asr_status_endpoint(monkeypatch, ready: bool) -> None:
    monkeypatch.setattr(get_providers().asr_local, "is_ready", lambda: ready)
    client = TestClient(app)
    resp = client.get("/api/v1/asr/offline/status", headers=AUTH_HEADERS)
    assert resp.status_code == 200
    data = resp.json()
    assert data == {"ready": ready}
    assert "model_dir" not in data
    assert "model_file" not in data
    assert "engine" not in data


def _auth_headers() -> dict[str, str]:
    token = create_access_token(uuid4())
    return {"Host": "localhost", "Authorization": f"Bearer {token}"}


def test_offline_asr_transcribe_requires_auth() -> None:
    client = TestClient(app, headers={"Host": "localhost"})
    resp = client.post(
        "/api/v1/asr/offline/transcribe",
        files={"file": ("empty.wav", b"RIFF", "audio/wav")},
    )
    assert resp.status_code == 401


def test_offline_asr_transcribe_authorized_validates_payload() -> None:
    client = TestClient(app)
    resp = client.post(
        "/api/v1/asr/offline/transcribe",
        files={"file": ("empty.wav", b"", "audio/wav")},
        headers=_auth_headers(),
    )
    assert resp.status_code in (400, 503)


def test_offline_asr_http_e2e_and_accuracy() -> None:
    local = get_providers().asr_local
    if not local.is_ready():
        pytest.skip("Offline ASR model not downloaded")

    test_cases = [
        ("使用洛必达法则求极限之前必须先检查是否为未定式。", "zh-CN-YunxiNeural"),
        ("拉格朗日中值定理要求函数在闭区间连续且在开区间可导。", "zh-CN-XiaoxiaoNeural"),
        ("拥塞控制中的慢启动阶段会按指数规律增大拥塞窗口。", "zh-CN-XiaoxiaoNeural"),
        ("红黑树的插入和删除操作时间复杂度都是对数级别。", "zh-CN-YunxiNeural"),
    ]

    try:
        import edge_tts
        import soundfile as sf
    except ImportError:
        pytest.skip("edge_tts/soundfile required to synthesize Mandarin test clips")

    client = TestClient(app)
    total_ref_len = 0
    total_edits = 0

    for idx, (ref_text, voice) in enumerate(test_cases):
        mp3_buf = bytearray()

        async def _synth() -> None:
            comm = edge_tts.Communicate(ref_text, voice)
            async for chunk in comm.stream():
                if chunk["type"] == "audio":
                    mp3_buf.extend(chunk["data"])

        asyncio.run(_synth())
        assert len(mp3_buf) > 500
        arr, sr = sf.read(io.BytesIO(bytes(mp3_buf)), dtype="float32")
        if arr.ndim > 1:
            arr = arr.mean(axis=1)
        wav_buf = io.BytesIO()
        sf.write(wav_buf, arr, sr, format="WAV", subtype="PCM_16")
        wav_bytes = wav_buf.getvalue()

        resp = client.post(
            "/api/v1/asr/offline/transcribe",
            files={"file": (f"sample_{idx}.wav", wav_bytes, "audio/wav")},
            data={"use_default_glossary": "true"},
            headers=_auth_headers(),
        )
        assert resp.status_code == 200, resp.text
        data = resp.json()
        assert data["duration_sec"] > 0.5
        m = compute_zh_cer(ref_text, data["text"])
        total_ref_len += m["ref_len"]
        total_edits += m["edits"]

    overall_cer = total_edits / max(1, total_ref_len)
    overall_acc = (1.0 - overall_cer) * 100.0
    assert overall_acc >= 99.5, f"Overall accuracy {overall_acc:.2f}% < 99.5% (edits={total_edits}/{total_ref_len})"
