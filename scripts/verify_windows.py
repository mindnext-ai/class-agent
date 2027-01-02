"""Windows build for Class Agent. All installations, keys and reports stay next to the checkout."""
from __future__ import annotations

import hashlib
import os
from pathlib import Path
import re
import secrets
import shutil
import subprocess
import sys
import tempfile
import time
import traceback
from collections import Counter
from xml.etree import ElementTree as ET
from zipfile import ZipFile

PROJECT = Path(__file__).resolve().parents[1]
ROOT = PROJECT.parent
TOOLS = ROOT / ".tools"
ANDROID = PROJECT / "android-app"
SDK = TOOLS / "sdk"
CACHE = TOOLS / "downloads"
GRADLE = TOOLS / "gradle-9.5.0" / "bin" / "gradle.bat"
ENV = os.environ.copy()
ENV.update(
    ANDROID_HOME=str(SDK), ANDROID_SDK_ROOT=str(SDK),
    ANDROID_USER_HOME=str(TOOLS / "android-user"),
    GRADLE_USER_HOME=str(TOOLS / "gradle-cache"),
    PIP_CACHE_DIR=str(TOOLS / "pip-cache"),
    PYTHONUTF8="1", PYTHONNOUSERSITE="1",
)
CLASSES = {
    "agent.ClockDeliveryRegressionTest": 5, "agent.StudyLoopRegressionTest": 12,
    "asr.CaptureLoopTest": 3, "asr.RecordingFilesTest": 6,
    "data.AgentLocalStoreRegressionTest": 6, "data.InstallationIdentityTest": 4,
    "ui.CourseEditsRegressionTest": 4,
}
BACKEND = [
    "test_p0_01_two_new_installations_and_restart",
    "test_p0_01_closed_demo_and_retired_session_generation",
    "test_authenticated_plan_is_a_proposal_only",
]
LOG = ROOT / "ClassAgent-build.log"
RUN = ROOT / "build-results" / (time.strftime("%Y%m%d-%H%M%S") + "-" + str(os.getpid()))
GOOGLE = "https://dl.google.com/android/repository/"
BUILD_TOOLS = SDK / "build-tools" / "36.0.0"


def say(line=""):
    line = str(line).rstrip()
    print(line, flush=True)
    with LOG.open("a", encoding="utf-8") as log:
        print(line, file=log)


def run(cmd, cwd=PROJECT, extra=None, interactive=False):
    args = list(map(str, cmd))
    env = ENV | (extra or {})
    say(">> " + " ".join(args))
    if interactive:
        subprocess.run(args, cwd=cwd, env=env, check=True)
        return ""
    lines = []
    with subprocess.Popen(args, cwd=cwd, env=env, stderr=subprocess.STDOUT,
                          stdout=subprocess.PIPE, text=True, encoding="utf-8", errors="replace") as exe:
        for line in exe.stdout:
            say(line)
            lines.append(line)
        if exe.wait():
            raise RuntimeError(f"{Path(args[0]).name} returned {exe.returncode}")
    return "".join(lines)


def digest(path, algorithm="sha256"):
    with path.open("rb") as src:
        return hashlib.file_digest(src, algorithm).hexdigest()


def fetch(url, filename, checksum="", algorithm="sha256"):
    if not url.startswith("https://") or Path(filename).name != filename:
        raise ValueError("Expected HTTPS and a simple filename")
    dest = CACHE / filename
    if checksum and dest.is_file() and digest(dest, algorithm) == checksum:
        return dest
    part = dest.with_suffix(dest.suffix + ".part")
    say("Downloading " + filename)
    run(["curl.exe", "--fail", "--silent", "--show-error", "--location",
         "--proto", "=https", "--proto-redir", "=https", "--connect-timeout", "18",
         "--max-time", "1200", "--retry", "2", "--output", part, url])
    if checksum and digest(part, algorithm) != checksum:
        raise RuntimeError(f"Integrity mismatch for {filename}")
    part.replace(dest)
    return dest


def unpack(archive, target, expected):
    if (target / expected).is_file():
        return
    target.parent.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory(dir=TOOLS) as temp:
        folder = Path(temp)
        with ZipFile(archive) as z:
            for item in z.infolist():
                if not (folder / item.filename).resolve().is_relative_to(folder.resolve()):
                    raise ValueError("Invalid ZIP member")
            z.extractall(folder)
        roots = [p for p in folder.iterdir() if (p / expected).is_file()]
        if len(roots) != 1 or target.exists():
            raise RuntimeError(f"Check layout for {target}. Existing files have not been removed.")
        roots[0].rename(target)


def jdk():
    path = TOOLS / "jdk17"
    if not (path / "bin/javac.exe").exists():
        name = "microsoft-jdk-17.0.21.1-1-windows-x64.zip"
        base = "https://aka.ms/download-jdk/" + name
        try:
            value = fetch(base + ".sha256sum.txt", name + ".sha256").read_text("utf-8")
            sha = re.search(r"\b[0-9a-fA-F]{64}\b", value)
            if not sha:
                raise ValueError("No Microsoft OpenJDK checksum")
            archive = fetch(base, name, sha[0].lower())
        except (OSError, RuntimeError, ValueError) as err:
            say(err)
            import json
            url = "https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse"
            packages = json.loads(fetch(url, "adoptium-17.json").read_text("utf-8"))
            package = packages[0]["binary"]["package"]
            if not re.fullmatch(r"[0-9a-f]{64}", package["checksum"]):
                raise ValueError("Missing Temurin SHA256")
            archive = fetch(package["link"], package["name"], package["checksum"])
        unpack(archive, path, "bin/javac.exe")
    ENV["JAVA_HOME"] = str(path)
    ENV["PATH"] = str(path / "bin") + os.pathsep + ENV["PATH"]
    if "javac 17." not in run([path / "bin/javac.exe", "-version"]):
        raise RuntimeError("Expected JDK 17")


def sdk():
    target = SDK / "cmdline-tools/latest"
    manager = target / "bin/sdkmanager.bat"
    if not manager.is_file():
        say("Review Android SDK terms at https://developer.android.com/studio#terms")
        if input("Do you agree to the Android SDK license? [y/N] ").strip().lower() not in {"y", "yes"}:
            raise RuntimeError("Android SDK license not accepted")
        for version in (3, 2, 1):
            try:
                repo = ET.parse(fetch(GOOGLE + f"repository2-{version}.xml", "android-repository.xml"))
                for el in repo.iter():
                    el.tag = el.tag.rsplit("}", 1)[-1]
                packages = [p for p in repo.iter("remotePackage") if p.get("path") == "cmdline-tools;latest"]
                pkg = next(a for p in packages for a in p.iter("archive")
                           if a.findtext("host-os") == "windows" and a.find("complete") is not None)
                name = pkg.findtext("complete/url")
                checksum = pkg.findtext("complete/checksum", "").strip().lower()
                if not re.fullmatch(r"commandlinetools-win[\w.-]*\.zip", name or ""):
                    raise ValueError("Unexpected SDK URL")
                if not re.fullmatch(r"[a-f0-9]{40}|[a-f0-9]{64}", checksum):
                    raise ValueError("Missing SDK repository checksum")
                break
            except (RuntimeError, StopIteration, ET.ParseError, ValueError) as err:
                say(f"SDK metadata v{version} failed: {err}")
        else:
            raise RuntimeError("No signed-source Android command-line package metadata available")
        archive = fetch(GOOGLE + name, name, checksum, "sha1" if len(checksum) == 40 else "sha256")
        unpack(archive, target, "bin/sdkmanager.bat")
    required = {"platforms;android-37.0": SDK / "platforms/android-37.0/android.jar",
                "build-tools;36.0.0": BUILD_TOOLS / "apksigner.bat",
                "platform-tools": SDK / "platform-tools/adb.exe"}
    missing = [k for k, p in required.items() if not p.is_file()]
    if missing:
        say("Review and answer the SDK manager prompts in this window.")
        cli = manager.with_name("android.exe")
        # cmd.exe treats unquoted semicolons as batch argument separators.
        # Pass native SDK paths directly to the new Windows CLI, one package per call.
        for key in missing:
            if cli.is_file():
                run([cli, "--sdk=" + str(SDK), "sdk", "install", key.replace(";", "/")],
                    interactive=True)
            else:
                manifest = RUN / "sdk-package.txt"
                manifest.write_text(key + "\n", encoding="utf-8")
                run([manager, "--sdk_root=" + str(SDK), "--package_file=" + str(manifest)],
                    interactive=True)
            if not required[key].is_file():
                raise RuntimeError(f"SDK component missing after install: {key}")
    if not all(p.is_file() for p in required.values()):
        raise RuntimeError("SDK installation not complete")


def gradle():
    if not GRADLE.is_file():
        name = "gradle-9.5.0-bin.zip"
        archive = fetch("https://downloads.gradle.org/distributions/" + name, name,
                        "553c78f50dafcd54d65b9a444649057857469edf836431389695608536d6b746")
        unpack(archive, GRADLE.parents[1], "bin/gradle.bat")
    run([GRADLE, "--version"], ANDROID)


def verify(files, expected, count):
    actual = []
    for path in files:
        for case in ET.parse(path).iter("testcase"):
            key = case.get("classname", "").rsplit(".", 1)[-1], case.get("name")
            if any(child.tag in {"skipped", "failure", "error"} for child in case):
                raise RuntimeError(f"Failed or skipped: {key}")
            actual.append(key)
    if len(set(expected)) != count or Counter(actual) != Counter(expected):
        raise RuntimeError(f"Expected {count} distinct test names, got {actual}")
    say(f"PASS: {count} named tests, no skips")


def backend():
    server = PROJECT / "server"
    if sys.prefix == sys.base_prefix:
        raise RuntimeError("Run this script from the project virtual environment")
    if not (TOOLS / "python-deps.ok").is_file() or (TOOLS / "python-deps.ok").read_text() != digest(server / "pyproject.toml"):
        run([sys.executable, "-m", "pip", "--disable-pip-version-check", "install",
             "--retries", "2", "--timeout", "35", "--prefer-binary", ".[dev]"], server)
        (TOOLS / "python-deps.ok").write_text(digest(server / "pyproject.toml"))
    report = RUN / "integration.xml"
    run([sys.executable, "-m", "pytest", "-v", "tests/test_installation_sessions.py", f"--junitxml={report}"],
        server, {"JWT_SECRET_KEY": secrets.token_hex(32), "ENV_LOCK_ENABLED": "false",
                 "CORS_ORIGINS": '["https://ci.example.com"]'})
    verify([report], [("test_installation_sessions", n) for n in BACKEND], 3)


def tests():
    expected, filters = [], []
    for suffix, count in CLASSES.items():
        cls = "com.classagent.app." + suffix
        source = ANDROID / "app/src/test/java" / (cls.replace(".", "/") + ".kt")
        names = re.findall(r"@Test\s+fun\s+(\w+)\s*\(", source.read_text("utf-8"))
        if len(names) != count:
            raise RuntimeError(f"Unexpected test list in {cls}")
        expected.extend((suffix.split(".")[-1], name) for name in names)
        filters.extend(["--tests", cls])
    return expected, filters


def android_tests():
    expected, filters = tests()
    run([GRADLE, "--no-daemon", "--max-workers=2", "--console=plain", "--stacktrace",
         ":app:testSlimDebugUnitTest", "--rerun", *filters], ANDROID)
    folder = ANDROID / "app/build/test-results/testSlimDebugUnitTest"
    verify(folder.glob("TEST-*.xml"), expected, 40)
    for xml in folder.glob("TEST-*.xml"):
        shutil.copy2(xml, RUN)


def apk():
    run([GRADLE, "--no-daemon", "--max-workers=2", "--console=plain", "--stacktrace",
         ":app:assembleSlimDebug"], ANDROID)
    (candidate,) = (ANDROID / "app/build/outputs/apk/slim/debug").glob("*.apk")
    sig = run([BUILD_TOOLS / "apksigner.bat", "verify", "--verbose", "--print-certs", candidate])
    info = run([BUILD_TOOLS / "aapt.exe", "dump", "badging", candidate])
    if "package: name='com.classagent.app'" not in info or "sdkVersion:'26'" not in info:
        raise RuntimeError("Unexpected package ID or minSdk")
    (RUN / "signature.txt").write_text(sig, encoding="utf-8")
    (RUN / "package.txt").write_text(info, encoding="utf-8")
    result = RUN / "ClassAgent-slim-debug.apk"
    shutil.copyfile(candidate, result)
    if digest(result) != digest(candidate):
        raise RuntimeError("APK copy did not match")
    (RUN / "SHA256SUMS").write_text(digest(result) + "  " + result.name + "\n")
    say("VERIFIED APK: " + str(result))


def main():
    RUN.mkdir(parents=True)
    CACHE.mkdir(parents=True, exist_ok=True)
    say("Class Agent Windows verification: " + str(RUN))
    say("Project-local installation under " + str(TOOLS))
    failures = []
    for group in ([backend], [jdk, gradle, sdk, android_tests]):
        for step in group:
            try:
                say("START " + step.__name__)
                step()
            except Exception as err:
                say(traceback.format_exc())
                failures.append(f"{step.__name__}: {err}")
                break
    if failures:
        say("STOP: " + " / ".join(failures))
        return 1
    apk()
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception:
        say(traceback.format_exc())
        sys.exit(1)
