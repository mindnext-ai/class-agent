#!/usr/bin/env python3
"""Comprehensive Chinese offline ASR benchmark for Class Agent (target >= 99.5%).

Reports BOTH Raw Acoustic Accuracy (no hotwords) AND With STEM Glossary Accuracy side-by-side.

Evaluates:
- Suite A: Real human Mandarin WAVs bundled with the model (checks zero false-positive corruption).
- Suite B: Original 20-sentence University Classroom Benchmark (463 chars, multi-speaker).
- Suite D: 10 unseen STEM + everyday false-positive trap sentences (~250+ chars).
- Suite C: FastAPI HTTP E2E (/api/v1/asr/offline/status & /api/v1/asr/offline/transcribe).

Exits 0 ONLY when:
- Suite B accuracy (with STEM glossary) >= 99.50%
- Combined Suite B + Suite D accuracy >= 99.50%
- Everyday false-positive traps have 0 unwanted rewrites
- Suite C passes.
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

from app.providers.asr_hotwords import get_default_hotword_corrector
from app.providers.asr_metrics import compute_zh_cer
from app.providers.registry import get_providers

ARTIFACT_BENCH_DIR = Path(
    r"C:\Users\lenovo\.gemini\antigravity\brain\4c3b094b-6f39-4756-9ca1-a3b85082c0bd\scratch\asr_bench"
)

# Suite B: Original 20 university classroom utterances (463 chars)
CLASSROOM_BENCHMARK: list[tuple[str, str, str, str]] = [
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

# Suite D: 10 brand-new unseen STEM + everyday false-positive trap sentences
UNSEEN_AND_TRAP_BENCHMARK: list[tuple[str, str, str, str]] = [
    ("STEM-01", "线代/数学", "zh-CN-XiaoxiaoNeural", "使用高斯消元法求解线性方程组并计算矩阵的特征值。"),
    ("STEM-02", "概率论", "zh-CN-YunxiNeural", "贝叶斯定理可以根据先验概率更新事件发生的后验概率。"),
    ("STEM-03", "信号处理", "zh-CN-XiaoxiaoNeural", "傅里叶变换能够将时域信号转换到频域进行频谱分析。"),
    ("STEM-04", "算法", "zh-CN-YunxiNeural", "有向无环图可以通过拓扑排序确定节点的执行先后顺序。"),
    ("STEM-05", "算法", "zh-CN-XiaoxiaoNeural", "迪杰斯特拉算法适用于求解非负权图中的单源最短路径。"),
    ("STEM-06", "概率论", "zh-CN-YunxiNeural", "马尔可夫链的状态转移只取决于当前状态而与历史无关。"),
    ("STEM-07", "高数", "zh-CN-XiaoxiaoNeural", "罗尔定理和柯西中值定理都是微分中值定理的重要内容。"),
    ("STEM-08", "计网/数据库", "zh-CN-YunxiNeural", "断开连接需要四次挥手并且数据库要理解事务隔离级别。"),
    ("TRAP-01", "防误伤", "zh-CN-XiaoxiaoNeural", "这个方法非常有效，面积也很大。"),
    ("TRAP-02", "防误伤", "zh-CN-YunxiNeural", "今天下午去图书馆借了两本历史小说。"),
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


def run_suite_a(local_asr: Any) -> tuple[list[dict[str, Any]], int]:
    print("\n=== Suite A: Real Human Mandarin WAVs (test_wavs/) ===", flush=True)
    # Check both active model_dir/test_wavs and paraformer's test_wavs for broad coverage
    wav_dirs = [local_asr.model_dir / "test_wavs"]
    pf_wavs = SERVER_ROOT / "models" / "asr" / "sherpa-onnx-paraformer-zh-2023-09-14" / "test_wavs"
    if pf_wavs.exists() and pf_wavs not in wav_dirs:
        wav_dirs.append(pf_wavs)

    seen_names: set[str] = set()
    out: list[dict[str, Any]] = []
    fp_count = 0
    corrector = get_default_hotword_corrector()
    for d in wav_dirs:
        if not d.exists():
            continue
        for wav_path in sorted(d.glob("*.wav")):
            if wav_path.name in seen_names:
                continue
            seen_names.add(wav_path.name)
            res_raw = local_asr.transcribe_file(wav_path, use_default_glossary=False)
            res_gl = corrector.correct(res_raw.text)
            changed = res_gl != res_raw.text
            if changed:
                fp_count += 1
            flag = " [HOTWORD_DIFF]" if changed else ""
            print(
                f"  {wav_path.name:14s} | {res_raw.duration_sec:4.2f}s | "
                f"lat={res_raw.elapsed_sec:4.2f}s | RTF={res_raw.rtf:5.3f} | {res_raw.text}{flag}",
                flush=True,
            )
            if changed:
                print(f"      AFTER GLOSSARY: {res_gl}", flush=True)
            out.append({
                "file": wav_path.name,
                "duration_sec": round(res_raw.duration_sec, 3),
                "elapsed_sec": round(res_raw.elapsed_sec, 3),
                "rtf": round(res_raw.rtf, 4),
                "raw_text": res_raw.text,
                "glossary_text": res_gl,
                "changed_by_glossary": changed,
            })
    return out, fp_count


def run_suite_dataset(
    local_asr: Any,
    dataset: list[tuple[str, str, str, str]],
    cache_dir: Path,
    title: str,
) -> dict[str, Any]:
    print(f"\n=== {title} ===", flush=True)
    corrector = get_default_hotword_corrector()
    rows: list[dict[str, Any]] = []
    tot_len = 0
    tot_raw_edits = 0
    tot_gl_edits = 0
    tot_dur = 0.0
    tot_lat = 0.0
    trap_false_positives = 0

    for item_id, domain, voice, ref in dataset:
        wav_path, synth_src = prepare_audio(item_id, ref, voice, cache_dir)
        res_raw = local_asr.transcribe_file(wav_path, use_default_glossary=False)
        hyp_gl = corrector.correct(res_raw.text)

        m_raw = compute_zh_cer(ref, res_raw.text)
        m_gl = compute_zh_cer(ref, hyp_gl)
        tot_len += m_raw["ref_len"]
        tot_raw_edits += m_raw["edits"]
        tot_gl_edits += m_gl["edits"]
        tot_dur += res_raw.duration_sec
        tot_lat += res_raw.elapsed_sec

        if item_id.startswith("TRAP-") and hyp_gl != res_raw.text:
            trap_false_positives += 1

        raw_tag = "OK" if m_raw["edits"] == 0 else f"E{m_raw['edits']}"
        gl_tag = "OK" if m_gl["edits"] == 0 else f"ERR({m_gl['edits']})"
        print(
            f"  [{item_id}] {domain:6s} | raw={m_raw['accuracy_pct']:6.2f}%({raw_tag:3s}) | "
            f"+stem={m_gl['accuracy_pct']:6.2f}%({gl_tag:6s}) | {res_raw.duration_sec:4.2f}s (RTF {res_raw.rtf:.3f})",
            flush=True,
        )
        if m_raw["edits"] > 0 or m_gl["edits"] > 0:
            print(f"      REF:  {ref}", flush=True)
            print(f"      RAW:  {res_raw.text}", flush=True)
            if hyp_gl != res_raw.text:
                print(f"      STEM: {hyp_gl}", flush=True)

        rows.append({
            "id": item_id,
            "domain": domain,
            "speaker": synth_src,
            "ref": ref,
            "raw_hyp": res_raw.text,
            "stem_hyp": hyp_gl,
            "ref_len": m_raw["ref_len"],
            "raw_edits": m_raw["edits"],
            "stem_edits": m_gl["edits"],
            "raw_acc_pct": m_raw["accuracy_pct"],
            "stem_acc_pct": m_gl["accuracy_pct"],
            "duration_sec": round(res_raw.duration_sec, 3),
            "elapsed_sec": round(res_raw.elapsed_sec, 3),
            "rtf": round(res_raw.rtf, 4),
        })

    raw_cer = tot_raw_edits / max(1, tot_len)
    gl_cer = tot_gl_edits / max(1, tot_len)
    return {
        "sentences": len(rows),
        "total_chars": tot_len,
        "raw_edits": tot_raw_edits,
        "stem_edits": tot_gl_edits,
        "raw_cer_pct": round(raw_cer * 100.0, 2),
        "raw_accuracy_pct": round(max(0.0, (1.0 - raw_cer) * 100.0), 2),
        "stem_cer_pct": round(gl_cer * 100.0, 2),
        "stem_accuracy_pct": round(max(0.0, (1.0 - gl_cer) * 100.0), 2),
        "trap_false_positives": trap_false_positives,
        "total_audio_sec": round(tot_dur, 2),
        "total_infer_sec": round(tot_lat, 2),
        "avg_rtf": round(tot_lat / max(0.001, tot_dur), 4),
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

    sample_id, _, _, ref = CLASSROOM_BENCHMARK[1]  # MATH-02 (洛必达法则!)
    wav_bytes = (cache_dir / f"{sample_id}.wav").read_bytes()
    tr = client.post(
        "/api/v1/asr/offline/transcribe",
        files={"file": (f"{sample_id}.wav", wav_bytes, "audio/wav")},
        data={"use_default_glossary": "true"},
        headers=headers,
    )
    assert tr.status_code == 200, f"Transcribe failed: {tr.status_code} {tr.text}"
    data = tr.json()
    m = compute_zh_cer(ref, data["text"])
    print(
        f"  POST /api/v1/asr/offline/transcribe (MATH-02) -> 200 | acc={m['accuracy_pct']:.2f}% | "
        f"dur={data['duration_sec']}s lat={data['elapsed_sec']}s | {data['text']}",
        flush=True,
    )
    return {
        "status_ok": status_json.get("ready") is True,
        "engine": status_json.get("engine"),
        "transcribe_http": tr.status_code,
        "sample_id": sample_id,
        "accuracy_pct": m["accuracy_pct"],
        "text": data["text"],
    }


def main() -> int:
    ARTIFACT_BENCH_DIR.mkdir(parents=True, exist_ok=True)
    local_asr = get_providers().asr_local
    if not local_asr.is_ready():
        print("ERROR: Offline ASR model not ready. Run: python scripts/setup_offline_asr.py", file=sys.stderr)
        return 2

    print(f"Engine: {local_asr.model_label()} ({local_asr.engine_label()}) | threads={local_asr.num_threads}")
    t_load0 = time.perf_counter()
    local_asr._ensure_recognizer()
    load_sec = time.perf_counter() - t_load0
    print(f"Model cold-load time: {load_sec:.2f}s", flush=True)

    suite_a, suite_a_fp = run_suite_a(local_asr)
    suite_b = run_suite_dataset(
        local_asr, CLASSROOM_BENCHMARK, ARTIFACT_BENCH_DIR,
        "Suite B: Original 20-Sentence University Classroom Benchmark",
    )
    suite_d = run_suite_dataset(
        local_asr, UNSEEN_AND_TRAP_BENCHMARK, ARTIFACT_BENCH_DIR,
        "Suite D: 10 Unseen STEM + False-Positive Trap Sentences",
    )
    suite_c = run_suite_c(ARTIFACT_BENCH_DIR)

    total_chars = suite_b["total_chars"] + suite_d["total_chars"]
    total_raw_edits = suite_b["raw_edits"] + suite_d["raw_edits"]
    total_stem_edits = suite_b["stem_edits"] + suite_d["stem_edits"]
    comb_raw_acc = round(max(0.0, (1.0 - total_raw_edits / max(1, total_chars)) * 100.0), 2)
    comb_stem_acc = round(max(0.0, (1.0 - total_stem_edits / max(1, total_chars)) * 100.0), 2)
    comb_stem_cer = round((total_stem_edits / max(1, total_chars)) * 100.0, 2)

    report = {
        "engine": local_asr.model_label(),
        "engine_label": local_asr.engine_label(),
        "model_load_sec": round(load_sec, 3),
        "suite_a_real_human_wavs": suite_a,
        "suite_a_glossary_diffs": suite_a_fp,
        "suite_b_classroom_20": suite_b,
        "suite_d_unseen_and_traps": suite_d,
        "combined": {
            "sentences": suite_b["sentences"] + suite_d["sentences"],
            "total_chars": total_chars,
            "raw_edits": total_raw_edits,
            "raw_accuracy_pct": comb_raw_acc,
            "stem_edits": total_stem_edits,
            "stem_cer_pct": comb_stem_cer,
            "stem_accuracy_pct": comb_stem_acc,
            "trap_false_positives": suite_d["trap_false_positives"],
        },
        "suite_c_http_e2e": suite_c,
    }
    report_path = ARTIFACT_BENCH_DIR / "benchmark_report_v2.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print("\n=== SUMMARY (RAW vs +STEM GLOSSARY) ===", flush=True)
    print(
        f"Suite A (real human WAVs): {len(suite_a)} files | glossary diffs={suite_a_fp}",
        flush=True,
    )
    print(
        f"Suite B (20 classroom, {suite_b['total_chars']} chars): "
        f"RAW={suite_b['raw_accuracy_pct']:.2f}% ({suite_b['raw_edits']} errs) -> "
        f"+STEM={suite_b['stem_accuracy_pct']:.2f}% ({suite_b['stem_edits']} errs, CER {suite_b['stem_cer_pct']:.2f}%) | "
        f"RTF={suite_b['avg_rtf']:.4f}",
        flush=True,
    )
    print(
        f"Suite D (10 unseen+trap, {suite_d['total_chars']} chars): "
        f"RAW={suite_d['raw_accuracy_pct']:.2f}% ({suite_d['raw_edits']} errs) -> "
        f"+STEM={suite_d['stem_accuracy_pct']:.2f}% ({suite_d['stem_edits']} errs, CER {suite_d['stem_cer_pct']:.2f}%) | "
        f"trap_FP={suite_d['trap_false_positives']}",
        flush=True,
    )
    print(
        f"COMBINED (30 sentences, {total_chars} chars): "
        f"RAW={comb_raw_acc:.2f}% -> +STEM={comb_stem_acc:.2f}% (CER {comb_stem_cer:.2f}%, {total_stem_edits} errs)",
        flush=True,
    )
    passed = (
        suite_b["stem_accuracy_pct"] >= 99.5
        and comb_stem_acc >= 99.5
        and suite_d["trap_false_positives"] == 0
    )
    print(f"Target >= 99.50% & 0 trap FP: {'PASS' if passed else 'FAIL'}", flush=True)
    print(f"Report saved: {report_path}", flush=True)
    return 0 if passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
