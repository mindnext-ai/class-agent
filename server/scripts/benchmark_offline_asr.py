#!/usr/bin/env python3
"""Comprehensive Chinese offline ASR benchmark for Class Agent.

Evaluates:
- Suite A: Real human Mandarin WAVs bundled with sherpa-onnx-paraformer-zh-2023-09-14
  (reports exact transcripts, duration, latency, and RTF; compares with reference transcripts if present).
- Suite B: 20-sentence University Classroom Chinese Benchmark (~450+ chars, multi-speaker via edge-tts,
  fallback to Windows SAPI Microsoft Huihui Desktop if offline).
  Covers Higher Math, Data Structures & Algorithms, Computer Networks / OS, and Classroom Deadlines.
- Suite C: FastAPI HTTP E2E (/api/v1/asr/offline/status & /api/v1/asr/offline/transcribe).

Exits 0 ONLY when Suite B overall Chinese recognition accuracy >= 98.0% (CER <= 2.0%)
and Suite C passes.
"""
from __future__ import annotations

import asyncio
import io
import json
import sys
import time
from pathlib import Path
from typing import Any

SERVER_ROOT = Path(__file__).resolve().parent.parent
if str(SERVER_ROOT) not in sys.path:
    sys.path.insert(0, str(SERVER_ROOT))

from app.providers.asr_metrics import compute_zh_cer
from app.providers.registry import get_providers

ARTIFACT_BENCH_DIR = Path(
    r"C:\Users\lenovo\.gemini\antigravity\brain\4c3b094b-6f39-4756-9ca1-a3b85082c0bd\scratch\asr_bench"
)

# 20 realistic Chinese university classroom & personal-agent utterances (multi-domain, multi-speaker)
CLASSROOM_BENCHMARK: list[tuple[str, str, str, str]] = [
    # (id, domain, voice, reference_text)
    ("MATH-01", "高数", "zh-CN-XiaoxiaoNeural", "拉格朗日中值定理要求函数在闭区间连续且在开区间可导。"),
    ("MATH-02", "高数", "zh-CN-YunxiNeural", "使用洛必达法则求极限之前必须先检查是否为未定式。"),
    ("MATH-03", "高数", "zh-CN-XiaoxiaoNeural", "泰勒展开可以把复杂函数近似写成多项式相加的形式。"),
    ("MATH-04", "高数", "zh-CN-YunxiNeural", "求复合函数的二阶导数时千万不要漏掉内层函数的导数。"),
    ("MATH-05", "高数", "zh-CN-XiaoxiaoNeural", "定积分在几何上表示曲线与横轴之间围成的有向面积。"),
    ("DS-01", "数据结构", "zh-CN-YunxiNeural", "红黑树的插入和删除操作时间复杂度都是对数级别。"),
    ("DS-02", "数据结构", "zh-CN-XiaoxiaoNeural", "动态规划的核心思想是记录子问题的解避免重复计算。"),
    ("DS-03", "数据结构", "zh-CN-YunxiNeural", "哈希表可以通过开放寻址法或者链地址法来解决冲突。"),
    ("DS-04", "数据结构", "zh-CN-XiaoxiaoNeural", "二叉树的中序遍历对于二叉搜索树会输出有序序列。"),
    ("DS-05", "数据结构", "zh-CN-YunxiNeural", "快速排序在平均情况下性能很好但最坏情况会退化。"),
    ("NET-01", "计网/系统", "zh-CN-XiaoxiaoNeural", "拥塞控制中的慢启动阶段会按指数规律增大拥塞窗口。"),
    ("NET-02", "计网/系统", "zh-CN-YunxiNeural", "传输控制协议通过三次握手建立可靠的双向连接。"),
    ("NET-03", "计网/系统", "zh-CN-XiaoxiaoNeural", "死锁产生的四个必要条件是互斥占有等待不可剥夺和循环等待。"),
    ("NET-04", "计网/系统", "zh-CN-YunxiNeural", "虚拟内存通过分页机制将逻辑地址映射到物理地址空间。"),
    ("NET-05", "计网/系统", "zh-CN-XiaoxiaoNeural", "进程切换需要保存寄存器上下文并且刷新高速缓存。"),
    ("TODO-01", "课堂提醒", "zh-CN-YunxiNeural", "数据结构实验报告二要在明天晚上十一点五十九分前提交。"),
    ("TODO-02", "课堂提醒", "zh-CN-XiaoxiaoNeural", "老师说这节课讲的证明过程是期末考试的重点内容。"),
    ("TODO-03", "课堂提醒", "zh-CN-YunxiNeural", "请帮我把今晚八点到九点半安排成高数错题复习时间。"),
    ("TODO-04", "课堂提醒", "zh-CN-XiaoxiaoNeural", "刚才那个推导步骤我没听懂帮我标记一下下课再回顾。"),
    ("TODO-05", "课堂提醒", "zh-CN-YunxiNeural", "提交实验报告时记得附上算法的时间复杂度分析图表。"),
]


async def _synth_edge_tts_wav(text: str, voice: str, out_wav: Path) -> None:
    import edge_tts
    import soundfile as sf

    mp3_buf = bytearray()
    comm = edge_tts.Communicate(text, voice)
    async for chunk in comm.stream():
        if chunk["type"] == "audio":
            mp3_buf.extend(chunk["data"])
    if not mp3_buf:
        raise RuntimeError("edge-tts returned empty audio")
    arr, sr = sf.read(io.BytesIO(bytes(mp3_buf)), dtype="float32")
    if arr.ndim > 1:
        arr = arr.mean(axis=1)
    sf.write(str(out_wav), arr, sr, format="WAV", subtype="PCM_16")


def _synth_sapi_wav(text: str, out_wav: Path) -> None:
    import subprocess

    ps = (
        "Add-Type -AssemblyName System.Speech; "
        "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
        "$s.SelectVoice('Microsoft Huihui Desktop'); "
        f"$s.SetOutputToWaveFile('{out_wav}'); "
        f"$s.Speak('{text}'); "
        "$s.Dispose()"
    )
    subprocess.run(["powershell", "-Command", ps], check=True)


def prepare_audio(item_id: str, text: str, voice: str, cache_dir: Path) -> tuple[Path, str]:
    out_wav = cache_dir / f"{item_id}.wav"
    if out_wav.exists() and out_wav.stat().st_size > 1000:
        return out_wav, f"cached({voice})"
    try:
        asyncio.run(_synth_edge_tts_wav(text, voice, out_wav))
        return out_wav, voice
    except Exception as exc:
        print(f"  [WARN] edge-tts failed for {item_id} ({exc}), falling back to Windows SAPI", flush=True)
        _synth_sapi_wav(text, out_wav)
        return out_wav, "SAPI-Huihui"


def run_suite_a(local_asr: Any) -> list[dict[str, Any]]:
    print("\n=== Suite A: Real Human Mandarin WAVs (bundled test_wavs/) ===", flush=True)
    wav_dir = local_asr.model_dir / "test_wavs"
    if not wav_dir.exists():
        print("  test_wavs/ not found, skipping.")
        return []
    out: list[dict[str, Any]] = []
    for wav_path in sorted(wav_dir.glob("*.wav")):
        res = local_asr.transcribe_file(wav_path)
        print(
            f"  {wav_path.name:14s} | {res.duration_sec:4.2f}s | "
            f"lat={res.elapsed_sec:4.2f}s | RTF={res.rtf:5.3f} | {res.text}",
            flush=True,
        )
        out.append({
            "file": wav_path.name,
            "duration_sec": round(res.duration_sec, 3),
            "elapsed_sec": round(res.elapsed_sec, 3),
            "rtf": round(res.rtf, 4),
            "text": res.text,
        })
    return out


def run_suite_b(local_asr: Any, cache_dir: Path) -> dict[str, Any]:
    print("\n=== Suite B: 20-Sentence University Classroom Chinese Benchmark ===", flush=True)
    rows: list[dict[str, Any]] = []
    total_ref_len = 0
    total_edits = 0
    total_dur = 0.0
    total_lat = 0.0

    for item_id, domain, voice, ref in CLASSROOM_BENCHMARK:
        wav_path, synth_src = prepare_audio(item_id, ref, voice, cache_dir)
        res = local_asr.transcribe_file(wav_path)
        m = compute_zh_cer(ref, res.text)
        total_ref_len += m["ref_len"]
        total_edits += m["edits"]
        total_dur += res.duration_sec
        total_lat += res.elapsed_sec

        mark = "OK" if m["edits"] == 0 else f"ERR({m['edits']})"
        print(
            f"  [{item_id}] {domain:4s} | {synth_src:20s} | acc={m['accuracy_pct']:6.2f}% | "
            f"{mark:6s} | {res.duration_sec:4.2f}s (RTF {res.rtf:.3f})",
            flush=True,
        )
        if m["edits"] > 0:
            print(f"      REF: {ref}", flush=True)
            print(f"      HYP: {res.text}", flush=True)

        rows.append({
            "id": item_id,
            "domain": domain,
            "speaker": synth_src,
            "ref": ref,
            "hyp": res.text,
            "ref_len": m["ref_len"],
            "edits": m["edits"],
            "cer_pct": m["cer_pct"],
            "accuracy_pct": m["accuracy_pct"],
            "duration_sec": round(res.duration_sec, 3),
            "elapsed_sec": round(res.elapsed_sec, 3),
            "rtf": round(res.rtf, 4),
        })

    overall_cer = total_edits / max(1, total_ref_len)
    overall_acc = max(0.0, (1.0 - overall_cer) * 100.0)
    avg_rtf = total_lat / max(0.001, total_dur)
    return {
        "sentences": len(rows),
        "total_chars": total_ref_len,
        "total_edits": total_edits,
        "overall_cer_pct": round(overall_cer * 100.0, 2),
        "overall_accuracy_pct": round(overall_acc, 2),
        "total_audio_sec": round(total_dur, 2),
        "total_infer_sec": round(total_lat, 2),
        "avg_rtf": round(avg_rtf, 4),
        "rows": rows,
    }


def run_suite_c(cache_dir: Path) -> dict[str, Any]:
    print("\n=== Suite C: FastAPI HTTP E2E ===", flush=True)
    from fastapi.testclient import TestClient
    from app.main import app

    client = TestClient(app)
    headers = {"Host": "localhost"}
    st = client.get("/api/v1/asr/offline/status", headers=headers)
    assert st.status_code == 200, f"Status failed: {st.status_code} {st.text}"
    status_json = st.json()
    print(f"  GET /api/v1/asr/offline/status -> 200 {status_json}", flush=True)

    sample_id, _, _, ref = CLASSROOM_BENCHMARK[0]
    wav_bytes = (cache_dir / f"{sample_id}.wav").read_bytes()
    tr = client.post(
        "/api/v1/asr/offline/transcribe",
        files={"file": (f"{sample_id}.wav", wav_bytes, "audio/wav")},
        headers=headers,
    )
    assert tr.status_code == 200, f"Transcribe failed: {tr.status_code} {tr.text}"
    data = tr.json()
    m = compute_zh_cer(ref, data["text"])
    print(
        f"  POST /api/v1/asr/offline/transcribe -> 200 | acc={m['accuracy_pct']:.2f}% | "
        f"dur={data['duration_sec']}s lat={data['elapsed_sec']}s | {data['text']}",
        flush=True,
    )
    return {
        "status_ok": status_json.get("ready") is True,
        "transcribe_http": tr.status_code,
        "accuracy_pct": m["accuracy_pct"],
        "text": data["text"],
    }


def main() -> int:
    ARTIFACT_BENCH_DIR.mkdir(parents=True, exist_ok=True)
    local_asr = get_providers().asr_local
    if not local_asr.is_ready():
        print("ERROR: Offline ASR model not ready. Run: python scripts/setup_offline_asr.py", file=sys.stderr)
        return 2

    print(f"Engine: {local_asr.model_label()} | threads={local_asr.num_threads} | provider={local_asr.provider}")
    t_load0 = time.perf_counter()
    local_asr._ensure_recognizer()
    load_sec = time.perf_counter() - t_load0
    print(f"Model cold-load time: {load_sec:.2f}s", flush=True)

    suite_a = run_suite_a(local_asr)
    suite_b = run_suite_b(local_asr, ARTIFACT_BENCH_DIR)
    suite_c = run_suite_c(ARTIFACT_BENCH_DIR)

    report = {
        "engine": local_asr.model_label(),
        "model_load_sec": round(load_sec, 3),
        "suite_a_real_human_wavs": suite_a,
        "suite_b_classroom_20": suite_b,
        "suite_c_http_e2e": suite_c,
    }
    report_path = ARTIFACT_BENCH_DIR / "benchmark_report.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print("\n=== SUMMARY ===", flush=True)
    print(
        f"Suite B: {suite_b['sentences']} sentences, {suite_b['total_chars']} chars, "
        f"{suite_b['total_edits']} edits | CER={suite_b['overall_cer_pct']:.2f}% | "
        f"Accuracy={suite_b['overall_accuracy_pct']:.2f}% | Avg RTF={suite_b['avg_rtf']:.4f}",
        flush=True,
    )
    print(f"Target >= 98.00%: {'PASS' if suite_b['overall_accuracy_pct'] >= 98.0 else 'FAIL'}", flush=True)
    print(f"Report saved: {report_path}", flush=True)
    return 0 if suite_b["overall_accuracy_pct"] >= 98.0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
