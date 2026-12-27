from __future__ import annotations

from typing import Optional

from fastapi import APIRouter
from pydantic import BaseModel, Field

from app.core.config import get_settings
from app.providers.registry import get_providers
from app.services.persona import build_soul_system_prompt

router = APIRouter(prefix="/agent", tags=["agent-chat"])


class ChatSoulInput(BaseModel):
    agent_name: str = Field(default="小研", max_length=64)
    user_call_name: str = Field(default="你", max_length=64)
    persona_preset: str = Field(default="warm_buddy")
    custom_prompt: str = Field(default="", max_length=2000)


class AgentChatRequest(BaseModel):
    question: str = Field(min_length=1, max_length=2000)
    soul: ChatSoulInput = Field(default_factory=ChatSoulInput)
    memories: list[str] = Field(default_factory=list)


class AgentChatResponse(BaseModel):
    answer: str
    citation_label: Optional[str] = None
    provider: str
    model: str


def _local_persona_reply(req: AgentChatRequest) -> AgentChatResponse:
    call = req.soul.user_call_name.strip() or "你"
    mem_hint = f"（我记得「{req.memories[0]}」）" if req.memories else ""
    q = req.question
    if "作业" in q or "ddl" in q.lower():
        core = "最急的是《数据结构》实验报告二（明天 23:59 截止，需附时间复杂度分析）。"
        citation = "42:18"
    elif "复习" in q or "没听懂" in q:
        core = "优先复习「拉格朗日中值定理」，上次你点了没听懂，花 5 分钟过一遍原句和例题推导。"
        citation = "28:14"
    elif "今晚" in q or "安排" in q or "干嘛" in q:
        core = "建议顺序：1) 19:30–20:30《数据结构》实验报告二；2) 20:35–20:45 回顾「拉格朗日中值定理」。"
        citation = None
    else:
        core = f"已收到「{q}」。填入 LLM API Key 后我会直接调用云端模型结合课堂原文与长期记忆回答。"
        citation = None

    if req.soul.persona_preset == "strict_senior":
        text = f"{call}，直接干重点：{core}{mem_hint} 现在就开始。"
    elif req.soul.persona_preset == "calm_mentor":
        text = f"{call}，按优先级来看：{core}{mem_hint} 建议先定完成标准再动手。"
    elif req.soul.persona_preset == "sharp_coach":
        text = f"{call}，DDL 可不会等你：{core}{mem_hint} 搞定它就能安心休息。"
    else:
        text = f"{call}别慌，{core}{mem_hint} 一步一步来，我陪着{call}。"

    return AgentChatResponse(
        answer=text,
        citation_label=citation,
        provider="local_fallback",
        model="rule-persona",
    )


@router.post("/chat", response_model=AgentChatResponse)
async def agent_chat(payload: AgentChatRequest) -> AgentChatResponse:
    settings = get_settings()
    if settings.llm_strong_base_url and settings.llm_strong_api_key:
        system_prompt = build_soul_system_prompt(
            agent_name=payload.soul.agent_name,
            user_call_name=payload.soul.user_call_name,
            persona_preset=payload.soul.persona_preset,
            custom_prompt=payload.soul.custom_prompt,
            memories=payload.memories,
        )
        providers = get_providers()
        try:
            answer = await providers.llm_strong.chat_text(
                system_prompt=system_prompt,
                user_prompt=payload.question,
                temperature=0.4,
            )
            return AgentChatResponse(
                answer=answer.strip(),
                citation_label=None,
                provider="llm_strong",
                model=settings.llm_strong_model,
            )
        except Exception:
            pass
    return _local_persona_reply(payload)
