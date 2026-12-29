from __future__ import annotations

import hashlib
import pathlib
import platform
from typing import Callable

from fastapi import Request
from fastapi.responses import JSONResponse
from starlette.middleware.base import BaseHTTPMiddleware

from app.core.config import Settings


def compute_machine_fingerprint() -> str:
    """Return a stable 32-char SHA-256 fingerprint derived from hostname + machine-id."""
    machine_id = ""
    for candidate in ("/etc/machine-id", "/var/lib/dbus/machine-id"):
        p = pathlib.Path(candidate)
        if p.exists():
            try:
                machine_id = p.read_text(encoding="utf-8").strip()
                if machine_id:
                    break
            except OSError:
                pass
    raw = f"{platform.node()}|{machine_id}"
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()[:32]


def verify_runtime_lock(settings: Settings) -> None:
    """Block startup on unauthorized machines when ENV_LOCK_ENABLED=true."""
    if not settings.env_lock_enabled:
        return

    allowed = set(settings.allowed_fingerprints())
    current = compute_machine_fingerprint()

    # In local development without an explicit allowlist, allow running locally.
    if not allowed and settings.app_env.lower() == "development":
        return

    if current not in allowed:
        raise RuntimeError(
            "Environment lock blocked startup: unauthorized machine.\n"
            f"Current fingerprint: {current}\n"
            "Unlock options:\n"
            "  1) Set ENV_LOCK_ENABLED=false in .env or environment.\n"
            f"  2) Add {current} to ENV_LOCK_ALLOWED_FINGERPRINTS in .env."
        )


def _extract_host_no_port(host_header: str) -> str:
    raw = host_header.strip().lower()
    if raw.startswith("["):
        end = raw.find("]")
        return raw[: end + 1] if end != -1 else raw
    if ":" in raw:
        return raw.rsplit(":", 1)[0]
    return raw


class HostAllowlistMiddleware(BaseHTTPMiddleware):
    """Reject requests whose HTTP Host header is not in the local/authorized allowlist."""

    def __init__(self, app: Callable, settings: Settings) -> None:
        super().__init__(app)
        self.enabled = settings.env_lock_enabled
        self.allowed_hosts = set(settings.allowed_hosts())

    async def dispatch(self, request: Request, call_next: Callable):
        if not self.enabled or not self.allowed_hosts:
            return await call_next(request)
        host = _extract_host_no_port(request.headers.get("host", ""))
        if host and host not in self.allowed_hosts:
            return JSONResponse(
                status_code=403,
                content={
                    "detail": "Access denied: backend is restricted to authorized local/server hosts.",
                    "host": host,
                },
            )
        return await call_next(request)
