#!/usr/bin/env python3
"""Download and extract the local offline Chinese Paraformer-zh ASR model for sherpa-onnx.

Usage:
    python scripts/setup_offline_asr.py
"""
from __future__ import annotations

import shutil
import sys
import tarfile
import urllib.request
from pathlib import Path

MODEL_NAME = "sherpa-onnx-paraformer-zh-2023-09-14"
MODEL_URL = f"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/{MODEL_NAME}.tar.bz2"
SERVER_ROOT = Path(__file__).resolve().parent.parent
MODELS_DIR = SERVER_ROOT / "models" / "asr"
TARGET_DIR = MODELS_DIR / MODEL_NAME
ARCHIVE_PATH = MODELS_DIR / f"{MODEL_NAME}.tar.bz2"


def is_model_ready(model_dir: Path) -> bool:
    tokens = model_dir / "tokens.txt"
    has_model = (model_dir / "model.int8.onnx").exists() or (model_dir / "model.onnx").exists()
    return tokens.exists() and has_model


def download_with_progress(url: str, dest: Path) -> None:
    print(f"[setup_offline_asr] Downloading {url}", flush=True)
    req = urllib.request.Request(url, headers={"User-Agent": "class-agent-setup/1.0"})
    last_pct = -1
    with urllib.request.urlopen(req, timeout=120) as resp, dest.open("wb") as out:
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
    MODELS_DIR.mkdir(parents=True, exist_ok=True)
    if is_model_ready(TARGET_DIR):
        print(f"[setup_offline_asr] Model already ready at {TARGET_DIR}")
        return 0

    tmp_archive = ARCHIVE_PATH.with_suffix(".bz2.part")
    try:
        download_with_progress(MODEL_URL, tmp_archive)
        tmp_archive.replace(ARCHIVE_PATH)
        print(f"[setup_offline_asr] Extracting {ARCHIVE_PATH.name} ...", flush=True)
        with tarfile.open(ARCHIVE_PATH, "r:bz2") as tf:
            # Safe extraction: guard against path traversal
            root_resolved = MODELS_DIR.resolve()
            for member in tf.getmembers():
                dest_path = (MODELS_DIR / member.name).resolve()
                if not str(dest_path).startswith(str(root_resolved)):
                    raise RuntimeError(f"Unsafe archive member path: {member.name}")
            tf.extractall(MODELS_DIR)
    finally:
        if tmp_archive.exists():
            tmp_archive.unlink()
        if ARCHIVE_PATH.exists() and is_model_ready(TARGET_DIR):
            ARCHIVE_PATH.unlink()

    if not is_model_ready(TARGET_DIR):
        print(f"[setup_offline_asr] ERROR: Missing expected files in {TARGET_DIR}", file=sys.stderr)
        return 1

    print(f"[setup_offline_asr] Ready: {TARGET_DIR}")
    for p in sorted(TARGET_DIR.iterdir()):
        size_mb = f" ({p.stat().st_size / 1048576:.1f} MB)" if p.is_file() else "/"
        print(f"  - {p.name}{size_mb}")
    test_wavs = TARGET_DIR / "test_wavs"
    if test_wavs.exists():
        print("  test_wavs:")
        for p in sorted(test_wavs.iterdir()):
            print(f"    * {p.name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
