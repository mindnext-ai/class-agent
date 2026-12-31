#!/usr/bin/env python3
"""
Full automated design-spec (design-agent.md) & E2E regression suite for Class Agent.
Stdlib-only Python.

Checks:
1. Cloud backend health (200), Host allowlist (403 on unauthorized Host),
   Flash pool SSE streaming, Pro pool quiz ui_card generation.
2. Android emulator health (auto-restarts Pixel_8_API_37 if throttled/ANR),
   APK installation, clean logcat monitoring (0 AndroidRuntime/FATAL/ANR).
3. Programmatic UI accessibility audit from uiautomator XML dump:
   - Clickable touch target sizes (>= 40dp minimum, flag < 44dp as P2)
   - Icon-only clickable controls have non-empty content-desc
   - Zero off-screen negative coordinate bounds
4. Automated screenshot matrix under scratch/design_audit/:
   - a1_home_light.png
   - a2_mode_active.png
   - a3_drawer_ime.png
   - a4_archive_light.png
   - a5_archive_modal.png
   - a6_me_light.png
   - a7_me_bottom.png
   - a8_home_dark.png
   - a9_me_dark.png
   - a10_font150_home.png
   - a11_font150_me.png
"""
from __future__ import annotations

import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

ADB = r"E:\Android\Sdk\platform-tools\adb.exe"
EMU = r"E:\Android\Sdk\emulator\emulator.exe"
APK = r"e:\Desktop\class-agent\android-app\app\build\outputs\apk\debug\app-debug.apk"
PKG = "com.classagent.app"
ACT = "com.classagent.app/.MainActivity"
BACKEND_BASE = os.environ.get("CLASS_AGENT_BASE_URL", "http://127.0.0.1:8001/api/v1")
OUT_DIR = Path(
    r"C:\Users\lenovo\.gemini\antigravity\brain\4c3b094b-6f39-4756-9ca1-a3b85082c0bd\scratch\design_audit"
)


def run_adb(*args: str, timeout: int = 30) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        [ADB, *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=timeout,
    )


def check_backend() -> list[dict[str, Any]]:
    results: list[dict[str, Any]] = []

    # 1. Health 200
    try:
        with urllib.request.urlopen(f"{BACKEND_BASE}/health", timeout=10) as resp:
            body = json.loads(resp.read().decode("utf-8"))
            ai = body.get("ai", {})
            results.append({
                "name": "backend_health",
                "status": "PASS" if resp.status == 200 else "FAIL",
                "detail": f"HTTP {resp.status}, flash={len(ai.get('llm_fast_models', []))}, pro={len(ai.get('llm_strong_models', []))}",
            })
    except Exception as exc:
        results.append({"name": "backend_health", "status": "FAIL", "detail": str(exc)})

    # 2. Evil Host 403
    try:
        req = urllib.request.Request(f"{BACKEND_BASE}/health", headers={"Host": "evil.example.com"})
        with urllib.request.urlopen(req, timeout=10) as resp:
            results.append({"name": "host_allowlist", "status": "FAIL", "detail": f"Unexpected HTTP {resp.status}"})
    except urllib.error.HTTPError as err:
        results.append({
            "name": "host_allowlist",
            "status": "PASS" if err.code == 403 else "FAIL",
            "detail": f"HTTP {err.code} (expected 403)",
        })
    except Exception as exc:
        results.append({"name": "host_allowlist", "status": "FAIL", "detail": str(exc)})

    # 3. Flash pool SSE
    def stream_once(q: str, timeout: int = 40) -> tuple[float, dict[str, Any], bool, int]:
        payload = {
            "question": q,
            "soul": {"agent_name": "小研", "user_call_name": "你", "persona_preset": "warm_buddy"},
            "memories": ["晚上20:00后专注度最高"],
            "history": [],
        }
        req = urllib.request.Request(
            f"{BACKEND_BASE}/agent/chat/stream",
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        t0 = time.time()
        meta: dict[str, Any] = {}
        has_card = False
        chars = 0
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            for raw in resp:
                s = raw.decode("utf-8", errors="replace").strip()
                if s.startswith("data:"):
                    try:
                        d = json.loads(s[5:].strip())
                    except json.JSONDecodeError:
                        continue
                    if d.get("type") == "meta":
                        meta = d
                    elif d.get("type") == "ui_card":
                        has_card = True
                    elif d.get("type") == "delta":
                        chars += len(d.get("text", ""))
        return round(time.time() - t0, 2), meta, has_card, chars

    try:
        dt, meta, _, chars = stream_once("1+1等于几，只回答数字")
        results.append({
            "name": "flash_stream",
            "status": "PASS" if meta.get("provider") == "llm_fast" and chars > 0 else "WARN",
            "detail": f"{dt}s provider={meta.get('provider')} model={meta.get('model')} chars={chars}",
        })
    except Exception as exc:
        results.append({"name": "flash_stream", "status": "FAIL", "detail": str(exc)})

    try:
        dt, meta, has_card, chars = stream_once("出两道Python基础选择题", timeout=45)
        results.append({
            "name": "pro_quiz_card",
            "status": "PASS" if meta.get("provider") == "llm_strong" and has_card else "WARN",
            "detail": f"{dt}s provider={meta.get('provider')} model={meta.get('model')} ui_card={has_card} chars={chars}",
        })
    except Exception as exc:
        results.append({"name": "pro_quiz_card", "status": "FAIL", "detail": str(exc)})

    return results


def restart_emulator() -> None:
    print("[EMU] Restarting Pixel_8_API_37 cleanly...", flush=True)
    run_adb("emu", "kill", timeout=10)
    time.sleep(3)
    env = os.environ.copy()
    env["ANDROID_HOME"] = r"E:\Android\Sdk"
    env["ANDROID_SDK_ROOT"] = r"E:\Android\Sdk"
    subprocess.Popen(
        [
            EMU, "-avd", "Pixel_8_API_37",
            "-no-snapshot-load", "-no-boot-anim",
            "-gpu", "swiftshader_indirect", "-memory", "3072",
        ],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        env=env,
        creationflags=getattr(subprocess, "DETACHED_PROCESS", 0),
    )
    run_adb("wait-for-device", timeout=90)
    for _ in range(45):
        r = run_adb("shell", "getprop", "sys.boot_completed", timeout=10)
        if r.stdout.strip() == "1":
            break
        time.sleep(2)
    time.sleep(3)
    run_adb("shell", "input", "keyevent", "82")
    run_adb("shell", "settings", "put", "system", "screen_off_timeout", "600000")
    run_adb("shell", "settings", "put", "secure", "show_ime_with_hard_keyboard", "1")
    print("[EMU] Boot complete.", flush=True)


def ensure_emulator_healthy() -> None:
    devs = run_adb("devices").stdout
    if "emulator-" not in devs or "offline" in devs:
        restart_emulator()
        return
    # Quick responsiveness check for ANR or high stall
    focus = run_adb("shell", "dumpsys", "window", timeout=15).stdout
    if "Application Not Responding" in focus:
        restart_emulator()
        return
    print("[EMU] Running emulator looks healthy.", flush=True)


def density_scale() -> float:
    out = run_adb("shell", "wm", "density").stdout
    m = re.search(r"(\d+)", out)
    dpi = int(m.group(1)) if m else 420
    return dpi / 160.0


def screenshot(name: str) -> Path:
    remote = f"/sdcard/{name}.png"
    local = OUT_DIR / f"{name}.png"
    run_adb("shell", "screencap", "-p", remote, timeout=20)
    run_adb("pull", remote, str(local), timeout=20)
    size = local.stat().st_size if local.exists() else 0
    print(f"  [SHOT] {name}.png ({size} bytes)", flush=True)
    return local


def dump_ui_xml(name: str) -> str:
    remote = f"/sdcard/{name}.xml"
    local = OUT_DIR / f"{name}.xml"
    run_adb("shell", "uiautomator", "dump", remote, timeout=20)
    run_adb("pull", remote, str(local), timeout=20)
    if local.exists():
        return local.read_text(encoding="utf-8", errors="replace")
    return ""


def audit_xml(xml_text: str, screen_label: str, scale: float) -> dict[str, Any]:
    findings: list[dict[str, str]] = []
    clickable_count = 0
    small_40 = 0
    small_44 = 0
    missing_desc = 0
    neg_bounds = 0

    for m in re.finditer(r"<node\s+([^>]+)>", xml_text):
        attrs = m.group(1)
        bm = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', attrs)
        if not bm:
            continue
        x1, y1, x2, y2 = map(int, bm.groups())
        if x1 < 0 or y1 < 0 or x2 < x1 or y2 < y1:
            neg_bounds += 1
            continue
        w_dp = (x2 - x1) / scale
        h_dp = (y2 - y1) / scale
        clickable = 'clickable="true"' in attrs
        tm = re.search(r'text="([^"]*)"', attrs)
        dm = re.search(r'content-desc="([^"]*)"', attrs)
        text = (tm.group(1) if tm else "").strip()
        desc = (dm.group(1) if dm else "").strip()

        if clickable:
            clickable_count += 1
            if w_dp > 0 and h_dp > 0:
                if min(w_dp, h_dp) < 40.0 and y2 < 2360 and y1 > 100:
                    small_40 += 1
                    findings.append({
                        "severity": "P0",
                        "screen": screen_label,
                        "msg": f"Touch target <40dp: {w_dp:.1f}x{h_dp:.1f}dp text={text!r} desc={desc!r} bounds=[{x1},{y1}][{x2},{y2}]",
                    })
                elif min(w_dp, h_dp) < 44.0 and y2 < 2360 and y1 > 100:
                    small_44 += 1
                    findings.append({
                        "severity": "P2",
                        "screen": screen_label,
                        "msg": f"Touch target <44dp (recommended): {w_dp:.1f}x{h_dp:.1f}dp text={text!r} desc={desc!r}",
                    })
            if not text and not desc:
                missing_desc += 1

    return {
        "screen": screen_label,
        "clickable_nodes": clickable_count,
        "targets_under_40dp": small_40,
        "targets_under_44dp": small_44,
        "clickable_without_self_label": missing_desc,
        "negative_bounds": neg_bounds,
        "findings": findings,
    }


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    print("=== Class Agent Automated Design & E2E Audit ===", flush=True)

    backend_results = check_backend()
    for r in backend_results:
        print(f"  [API] {r['name']}: {r['status']} — {r['detail']}", flush=True)

    ensure_emulator_healthy()
    scale = density_scale()
    print(f"[EMU] Display density scale={scale:.3f}", flush=True)

    print("[APP] Installing latest APK...", flush=True)
    inst = run_adb("install", "-r", APK, timeout=60)
    print("  " + inst.stdout.strip(), flush=True)

    run_adb("shell", "cmd", "uimode", "night", "no")
    run_adb("shell", "settings", "put", "system", "font_scale", "1.0")
    run_adb("logcat", "-c")
    run_adb("shell", "am", "force-stop", PKG)
    run_adb("shell", "am", "start", "-n", ACT)
    time.sleep(5)

    # Wait until main activity focused
    for _ in range(15):
        f = run_adb("shell", "dumpsys", "window").stdout
        if f"{PKG}/{PKG}.MainActivity" in f or f"{PKG}/com.classagent.app.MainActivity" in f:
            break
        time.sleep(1)
    time.sleep(3)

    ui_audits: list[dict[str, Any]] = []

    # 1. Home light + XML audit
    screenshot("a1_home_light")
    xml_home = dump_ui_xml("ui_a1_home")
    ui_audits.append(audit_xml(xml_home, "Home (Light)", scale))

    # 2. Mode popover -> 费曼教学 (top glass pill + dot on ✨)
    run_adb("shell", "input", "tap", "870", "236")
    time.sleep(0.7)
    run_adb("shell", "input", "tap", "620", "600")
    time.sleep(0.45)
    screenshot("a2_mode_active")

    # 3. Side Drawer + search IME lift
    run_adb("shell", "input", "tap", "100", "235")
    time.sleep(0.9)
    run_adb("shell", "input", "tap", "420", "2245")
    time.sleep(0.9)
    run_adb("shell", "input", "text", "Python")
    time.sleep(0.7)
    screenshot("a3_drawer_ime")
    run_adb("shell", "input", "keyevent", "4")
    time.sleep(0.5)
    run_adb("shell", "input", "tap", "980", "500")
    time.sleep(0.6)

    # 4. Archive tab + lecture modal
    run_adb("shell", "input", "tap", "540", "2227")
    time.sleep(1.0)
    screenshot("a4_archive_light")
    xml_archive = dump_ui_xml("ui_a4_archive")
    ui_audits.append(audit_xml(xml_archive, "Archive (Light)", scale))

    run_adb("shell", "input", "tap", "540", "1300")
    time.sleep(0.8)
    screenshot("a5_archive_modal")
    # Dismiss modal via tapping outside top area
    run_adb("shell", "input", "tap", "540", "300")
    time.sleep(0.6)

    # 5. Me tab top & bottom + XML audit
    run_adb("shell", "input", "tap", "850", "2227")
    time.sleep(1.0)
    screenshot("a6_me_light")
    xml_me = dump_ui_xml("ui_a6_me")
    ui_audits.append(audit_xml(xml_me, "Me (Light)", scale))

    run_adb("shell", "input", "swipe", "540", "1800", "540", "350", "400")
    time.sleep(0.8)
    screenshot("a7_me_bottom")

    # 6. Live Dark Mode (no Activity recreation!)
    run_adb("shell", "cmd", "uimode", "night", "yes")
    time.sleep(1.2)
    screenshot("a9_me_dark")
    run_adb("shell", "input", "tap", "229", "2227")
    time.sleep(1.0)
    screenshot("a8_home_dark")

    # 7. Large font accessibility (150%)
    run_adb("shell", "cmd", "uimode", "night", "no")
    run_adb("shell", "settings", "put", "system", "font_scale", "1.5")
    time.sleep(1.5)
    screenshot("a10_font150_home")
    run_adb("shell", "input", "tap", "850", "2227")
    time.sleep(1.2)
    screenshot("a11_font150_me")

    # Restore defaults
    run_adb("shell", "settings", "put", "system", "font_scale", "1.0")
    run_adb("shell", "cmd", "uimode", "night", "no")

    # Logcat check
    log_out = run_adb("logcat", "-d", "-s", "AndroidRuntime:E", "FATAL:E", "ActivityManager:E").stdout
    crash_lines = [
        ln for ln in log_out.splitlines()
        if any(k in ln for k in ("FATAL EXCEPTION", "ANR in com.classagent.app", "Process: com.classagent.app"))
    ]

    p0 = sum(1 for a in ui_audits for f in a["findings"] if f["severity"] == "P0")
    p2 = sum(1 for a in ui_audits for f in a["findings"] if f["severity"] == "P2")

    report = {
        "backend": backend_results,
        "ui_audits": ui_audits,
        "crash_or_anr_lines": crash_lines,
        "counts": {"P0": p0, "P1": len(crash_lines), "P2": p2},
        "screenshots_dir": str(OUT_DIR),
    }
    report_path = OUT_DIR / "report.json"
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print("\n=== DESIGN AUDIT SUMMARY (design-agent.md §8.2) ===", flush=True)
    print(f"P0={p0}, P1(crash/ANR)={len(crash_lines)}, P2={p2}", flush=True)
    for a in ui_audits:
        print(
            f"  [UI] {a['screen']}: clickable={a['clickable_nodes']} "
            f"<40dp={a['targets_under_40dp']} <44dp={a['targets_under_44dp']} neg={a['negative_bounds']}",
            flush=True,
        )
        for f in a["findings"][:6]:
            print(f"       [{f['severity']}] {f['msg']}", flush=True)
    if crash_lines:
        print("  [CRASH/ANR]:", *crash_lines[:5], sep="\n    ", flush=True)
    print(f"Report written to: {report_path}", flush=True)
    return 0 if (p0 == 0 and len(crash_lines) == 0) else 1


if __name__ == "__main__":
    sys.exit(main())
