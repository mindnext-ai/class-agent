from __future__ import annotations

from fastapi import APIRouter

from app.api.v1 import agent, asr, auth, chat, courses, health, memory, rag, sessions

api_router = APIRouter(prefix="/api/v1")
api_router.include_router(health.router)
api_router.include_router(asr.router)
api_router.include_router(rag.router)
api_router.include_router(auth.router)
api_router.include_router(courses.router)
api_router.include_router(sessions.router)
api_router.include_router(agent.router)
api_router.include_router(memory.router)
api_router.include_router(chat.router)
