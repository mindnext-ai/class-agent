from __future__ import annotations

import os

os.environ.setdefault("JWT_SECRET_KEY", "pytest-mock-jwt-secret-key-at-least-32-bytes")
os.environ.setdefault("CORS_ORIGINS", '["https://test.example.com"]')
