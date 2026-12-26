from __future__ import annotations

from fastapi import APIRouter

from app.api.v1 import agent, auth, courses, health, sessions

api_router = APIRouter(prefix="/api/v1")
api_router.include_router(health.router)
api_router.include_router(auth.router)
api_router.include_router(courses.router)
api_router.include_router(sessions.router)
api_router.include_router(agent.router)
