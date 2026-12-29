#!/usr/bin/env python3
"""
Encrypt / decrypt `server/.env` into `server/.env.enc` using Fernet (AES-128-CBC + HMAC-SHA256).

Usage:
  # Show current machine fingerprint
  python scripts/env_vault.py fingerprint

  # Encrypt .env bound to the current machine (default)
  python scripts/env_vault.py encrypt --machine-bound
  # Encrypt .env with a custom passphrase (portable to another host)
  python scripts/env_vault.py encrypt --key "your-passphrase"

  # Decrypt (unlock) .env.enc back to .env
  python scripts/env_vault.py decrypt --machine-bound
  python scripts/env_vault.py decrypt --key "your-passphrase"
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import os
import pathlib
import sys

from cryptography.fernet import Fernet, InvalidToken
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.kdf.pbkdf2 import PBKDF2HMAC

SERVER_DIR = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(SERVER_DIR))

from app.core.env_lock import compute_machine_fingerprint  # noqa: E402

SALT_BYTES = b"class-agent-env-vault-v1"


def _derive_fernet(secret: str) -> Fernet:
    kdf = PBKDF2HMAC(
        algorithm=hashes.SHA256(),
        length=32,
        salt=SALT_BYTES,
        iterations=200_000,
    )
    key = base64.urlsafe_b64encode(kdf.derive(secret.encode("utf-8")))
    return Fernet(key)


def _resolve_secret(args: argparse.Namespace) -> str:
    if args.machine_bound:
        return f"machine::{compute_machine_fingerprint()}"
    if args.key:
        return args.key
    env_key = os.environ.get("CLASS_AGENT_VAULT_KEY", "")
    if env_key:
        return env_key
    raise SystemExit("Please specify --machine-bound, --key <passphrase>, or CLASS_AGENT_VAULT_KEY.")


def main() -> None:
    parser = argparse.ArgumentParser(description="Class Agent .env encryption & unlock tool")
    sub = parser.add_subparsers(dest="cmd", required=True)

    sub.add_parser("fingerprint", help="Print current machine SHA-256 fingerprint")

    p_enc = sub.add_parser("encrypt", help="Encrypt .env into .env.enc")
    p_enc.add_argument("--src", default=str(SERVER_DIR / ".env"))
    p_enc.add_argument("--dst", default=str(SERVER_DIR / ".env.enc"))
    p_enc.add_argument("--machine-bound", action="store_true")
    p_enc.add_argument("--key", default="")
    p_enc.add_argument("--remove-plain", action="store_true", help="Delete plaintext .env after encrypting")

    p_dec = sub.add_parser("decrypt", help="Decrypt .env.enc back into .env")
    p_dec.add_argument("--src", default=str(SERVER_DIR / ".env.enc"))
    p_dec.add_argument("--dst", default=str(SERVER_DIR / ".env"))
    p_dec.add_argument("--machine-bound", action="store_true")
    p_dec.add_argument("--key", default="")

    args = parser.parse_args()

    if args.cmd == "fingerprint":
        print(compute_machine_fingerprint())
        return

    fernet = _derive_fernet(_resolve_secret(args))
    src = pathlib.Path(args.src)
    dst = pathlib.Path(args.dst)

    if args.cmd == "encrypt":
        if not src.exists():
            raise SystemExit(f"Source file not found: {src}")
        token = fernet.encrypt(src.read_bytes())
        dst.write_bytes(token)
        try:
            os.chmod(dst, 0o600)
        except OSError:
            pass
        if args.remove_plain:
            src.unlink()
        print(f"Encrypted {src.name} -> {dst.name} ({len(token)} bytes)")
        return

    if args.cmd == "decrypt":
        if not src.exists():
            raise SystemExit(f"Encrypted file not found: {src}")
        try:
            plain = fernet.decrypt(src.read_bytes())
        except InvalidToken as exc:
            raise SystemExit("Decryption failed: wrong passphrase or unauthorized machine fingerprint.") from exc
        dst.write_bytes(plain)
        try:
            os.chmod(dst, 0o600)
        except OSError:
            pass
        print(f"Decrypted {src.name} -> {dst.name} ({len(plain)} bytes)")


if __name__ == "__main__":
    main()
