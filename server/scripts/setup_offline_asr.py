#!/usr/bin/env python3
"""Download and extract local offline Chinese ASR models for sherpa-onnx.

Usage:
    python scripts/setup_offline_asr.py                # default: firered2 (2026 SOTA zh/en)
    python scripts/setup_offline_asr.py --model paraformer
"""
from __future__ import annotations

import argparse
import sys
import tarfile
import urllib.request
from pathlib import Path

MODELS: dict[str, str] = {
    "paraformer-2025-int8": "sherpa-onnx-paraformer-zh-int8-2025-10-07",
    "paraformer-2025-fp32": "sherpa-onnx-paraformer-zh-2025-10-07",
    "paraformer-2023": "sherpa-onnx-paraformer-zh-2023-09-14",
    "firered2": "sherpa-onnx-fire-red-asr2-ctc-zh_en-int8-2026-02-25",
}
RELEASE_BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models"
SERVER_ROOT = Path(__file__).resolve().parent.parent
MODELS_DIR = SERVER_ROOT / "models" / "asr"


def is_model_ready(model_dir: Path) -> bool:
    tokens = model_dir / "tokens.txt"
    has_model = any(model_dir.glob("*.onnx"))
    return tokens.exists() and has_model


def download_with_progress(url: str, dest: Path) -> None:
    print(f"[setup_offline_asr] Downloading {url}", flush=True)
    req = urllib.request.Request(url, headers={"User-Agent": "class-agent-setup/1.0"})
    last_pct = -1
    with urllib.request.urlopen(req, timeout=180) as resp, dest.open("wb") as out:
        total = int(resp.headers.get("Content-Length") or 0)
        done = 0
        while True:
            chunk = resp.read(1024 * 1024)
            if not chunk:
                break
            out.write(chunk)
            done += len(chunk)
            if total > 0:
                pct = int(done * 100 / total)
                if pct >= last_pct + 10 or pct == 100:
                    last_pct = pct
                    print(f"  {done / 1048576:.1f} / {total / 1048576:.1f} MB ({pct}%)", flush=True)
            else:
                print(f"  {done / 1048576:.1f} MB downloaded", flush=True)


def main() -> int:
    parser = argparse.ArgumentParser(description="Download local offline Chinese ASR model.")
    parser.add_argument(
        "--model",
        choices=sorted(MODELS.keys()),
        default="paraformer-2023",
        help="Model preset to download (default: paraformer-2023, highest verified zh STEM accuracy)",
    )
    args = parser.parse_args()

    model_name = MODELS[args.model]
    model_url = f"{RELEASE_BASE}/{model_name}.tar.bz2"
    target_dir = MODELS_DIR / model_name
    archive_path = MODELS_DIR / f"{model_name}.tar.bz2"

    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    if is_model_ready(target_dir):
        print(f"[setup_offline_asr] Model already ready at {target_dir}")
        for p in sorted(target_dir.iterdir()):
            size_mb = f" ({p.stat().st_size / 1048576:.1f} MB)" if p.is_file() else "/"
            print(f"  - {p.name}{size_mb}")
        return 0

    tmp_archive = archive_path.with_suffix(".bz2.part")
    try:
        download_with_progress(model_url, tmp_archive)
        tmp_archive.replace(archive_path)
        print(f"[setup_offline_asr] Extracting {archive_path.name} ...", flush=True)
        with tarfile.open(archive_path, "r:bz2") as tf:
            root_resolved = MODELS_DIR.resolve()
            for member in tf.getmembers():
                dest_path = (MODELS_DIR / member.name).resolve()
                if not str(dest_path).startswith(str(root_resolved)):
                    raise RuntimeError(f"Unsafe archive member path: {member.name}")
            tf.extractall(MODELS_DIR)
    finally:
        if tmp_archive.exists():
            tmp_archive.unlink()
        if archive_path.exists() and is_model_ready(target_dir):
            archive_path.unlink()

    if not is_model_ready(target_dir):
        print(f"[setup_offline_asr] ERROR: Missing expected files in {target_dir}", file=sys.stderr)
        return 1

    print(f"[setup_offline_asr] Ready: {target_dir}")
    for p in sorted(target_dir.iterdir()):
        size_mb = f" ({p.stat().st_size / 1048576:.1f} MB)" if p.is_file() else "/"
        print(f"  - {p.name}{size_mb}")
    test_wavs = target_dir / "test_wavs"
    if test_wavs.exists():
        print("  test_wavs:")
        for p in sorted(test_wavs.iterdir()):
            print(f"    * {p.name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
