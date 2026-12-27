from __future__ import annotations

from collections.abc import AsyncIterator
import json
import re
from typing import Any, Optional

from fastapi import APIRouter
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from app.core.config import get_settings
from app.providers.registry import get_providers
from app.services.persona import build_soul_system_prompt

router = APIRouter(prefix="/agent", tags=["agent-chat"])

_QUIZ_INTENT_RE = re.compile(
    r"(选择题|出题|出一套|来几道|出几道|测试一下|测一下|考考我|随堂测|小测|quiz|测验|练习题|刷题|巩固题|出个题)",
    re.IGNORECASE,
)


class ChatHistoryTurn(BaseModel):
    role: str = Field(pattern="^(user|assistant)$")
    content: str = Field(min_length=1, max_length=4000)


class ChatSoulInput(BaseModel):
    agent_name: str = Field(default="小研", max_length=64)
    user_call_name: str = Field(default="你", max_length=64)
    persona_preset: str = Field(default="warm_buddy")
    custom_prompt: str = Field(default="", max_length=2000)


class AgentChatRequest(BaseModel):
    question: str = Field(min_length=1, max_length=2000)
    soul: ChatSoulInput = Field(default_factory=ChatSoulInput)
    memories: list[str] = Field(default_factory=list)
    history: list[ChatHistoryTurn] = Field(default_factory=list)
    study_mode: bool = False
    feynman_mode: bool = False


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


def _wants_interactive_quiz(question: str) -> bool:
    return bool(_QUIZ_INTENT_RE.search(question))


def _history_dicts(history: list[ChatHistoryTurn]) -> list[dict[str, str]]:
    return [{"role": t.role, "content": t.content} for t in history[-12:]]


def _normalize_quiz_payload(raw: dict[str, Any]) -> Optional[dict[str, Any]]:
    raw_qs = raw.get("questions")
    if not isinstance(raw_qs, list) or not raw_qs:
        return None
    normalized_qs: list[dict[str, Any]] = []
    for idx, item in enumerate(raw_qs[:5], start=1):
        if not isinstance(item, dict):
            continue
        prompt = str(item.get("prompt", "")).strip()
        options_raw = item.get("options") or []
        options: list[dict[str, str]] = []
        for opt_idx, opt in enumerate(options_raw[:4]):
            default_key = chr(ord("A") + opt_idx)
            if isinstance(opt, dict):
                key = str(opt.get("key", default_key)).strip()[:1].upper() or default_key
                label = str(opt.get("label", "")).strip()
            else:
                key = default_key
                label = str(opt).strip()
            if label:
                options.append({"key": key, "label": label})
        correct_key = str(item.get("correct_key", "A")).strip()[:1].upper()
        if correct_key not in {o["key"] for o in options} and options:
            correct_key = options[0]["key"]
        if prompt and len(options) >= 2:
            normalized_qs.append({
                "id": f"q{idx}",
                "index": idx,
                "prompt": prompt,
                "options": options,
                "correct_key": correct_key,
                "explanation": str(item.get("explanation", "请结合定义与条件再核对一遍。")).strip(),
            })
    if not normalized_qs:
        return None
    open_prompt = str(raw.get("open_prompt", "")).strip()
    return {
        "title": str(raw.get("title", "随堂小测")).strip() or "随堂小测",
        "subtitle": str(raw.get("subtitle", f"共 {len(normalized_qs)} 题，全部作答后提交自动批改")).strip(),
        "questions": normalized_qs,
        "open_prompt": open_prompt if open_prompt else None,
    }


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
                history=_history_dicts(payload.history),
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


def _sse_line(data: dict) -> str:
    return f"data: {json.dumps(data, ensure_ascii=False)}\n\n"


_INTELLIGENT_UI_GUIDE = """
【原生互动组件协议（可自由组合）】
除普通 Markdown 与代码块外，你可以在回答的任意位置穿插一个或多个 ```ui JSON 块，让客户端直接渲染为原生可交互组件。
请根据内容自然选择，只在比纯文本更直观时使用，避免每句都套卡片：
1. 结论/状态标签 pills：
```ui
{"type":"pills","items":[{"label":"判断正确","tone":"accent"},{"label":"需要补细节","tone":"neutral"}]}
```
2. 流程/架构/分支图 flow（支持线性 steps 或双分支 branches）：
```ui
{"type":"flow","title":"流程示意","root":"相同初始状态 S0","branches":[{"title":"分支 A","items":["步骤1","结果A"]},{"title":"分支 B","items":["步骤1","结果B"]}],"footer":"总结说明"}
```
或者线性：
```ui
{"type":"flow","title":"数据流向","steps":[{"title":"输入层","items":["源代码","当前状态"]},{"title":"目标层","items":["执行结果","未来状态"]}],"arrow_label":"预测"}
```
3. 分层/优先级列表 layers：
```ui
{"type":"layers","title":"学习优先级","items":[{"label":"第一优先级","title":"核心定义","description":"先把条件与结论背透","badge":"关键"},{"label":"第二优先级","title":"典型例题","description":"做 3 道巩固题","badge":"推荐"}]}
```
4. 评分/维度表格 table：
```ui
{"type":"table","title":"掌握度评价","headers":["维度","当前表现"],"rows":[["概念理解","8/10"],["综合应用","6/10"]]}
```
5. 公式展示 formula：
```ui
{"type":"formula","expression":"f'(ξ) = (f(b) - f(a)) / (b - a)","caption":"拉格朗日中值定理"}
```
6. 可勾选行动清单 checklist（用户可点击打勾）：
```ui
{"type":"checklist","title":"今晚学习清单","items":["复习定义与条件","完成 2 道例题","整理错题笔记"]}
```
7. 并排对比卡 comparison：
```ui
{"type":"comparison","title":"核心区别","left":{"title":"浅拷贝","items":["只复制外层对象","嵌套对象共享引用"]},"right":{"title":"深拷贝","items":["递归复制全部层级","完全相互独立"]}}
```
8. 可翻转记忆闪卡 flashcard（用户点击翻面、切下一张）：
```ui
{"type":"flashcard","title":"概念闪卡","cards":[{"front":"拉格朗日中值定理的条件？","back":"闭区间连续，开区间可导。"}]}
```
9. 可展开知识点关系树/思维导图 mindmap（点击节点可继续追问）：
```ui
{"type":"mindmap","title":"微分中值定理家族","nodes":[{"label":"罗尔定理","children":["闭区间连续、开区间可导","f(a)=f(b) ⇒ f'(ξ)=0"]},{"label":"拉格朗日中值定理","children":["几何意义：切线平行割线","退化特例即罗尔定理"]}]}
```
输出 ```ui 块时，JSON 必须是单行或标准合法 JSON，不要在 JSON 里写注释。
"""


@router.post("/chat/stream")
async def agent_chat_stream(payload: AgentChatRequest) -> StreamingResponse:
    settings = get_settings()
    hist = _history_dicts(payload.history)

    async def event_generator() -> AsyncIterator[str]:
        if settings.llm_strong_base_url and settings.llm_strong_api_key:
            base_prompt = build_soul_system_prompt(
                agent_name=payload.soul.agent_name,
                user_call_name=payload.soul.user_call_name,
                persona_preset=payload.soul.persona_preset,
                custom_prompt=payload.soul.custom_prompt,
                memories=payload.memories,
            )
            study_instruction = (
                "【最高优先级 · 陪学引导模式（Study Mode）已开启】\n"
                "- 禁止直接给出最终作业答案、完整代码或整段现成解法。\n"
                "- 采用苏格拉底式启发教学：先确认用户理解到哪一步，再给 1-2 个小提示，最后抛一个引导问题。\n"
                "- 若用户只发了一个主题词（如“高数”“python”），简短回复 2 句并邀请对方说出具体卡在哪一题或哪一步。\n"
                if payload.study_mode
                else ""
            )
            feynman_instruction = (
                "【最高优先级 · 费曼教学模式（角色反转）已开启】\n"
                "你现在的身份是「认真听讲但容易困惑的同学」，用户是「老师」。\n"
                "严格规则（违反即失败）：\n"
                "1. 绝对不要主动输出代码脚本、周报、总结报告或长篇大论。\n"
                "2. 紧扣用户当前发送的科目/概念，不要强行扯到无关课程（如高数/周报）。\n"
                "3. 若用户只发了一个宽泛主题词（例如“python”“链表”“中值定理”），用 2-3 句自然口吻说「好呀，今天你来当老师教我这个！想先从哪个知识点讲起？」并可选给 3 个短例子（或一行 pills 标签）。\n"
                "4. 当用户真的开始讲解时：先复述你听懂的部分，再抓住 1 个模糊/跳步的地方礼貌追问；只有当用户讲完一个完整概念后，才用 ```ui 的 pills 与 table 给出掌握度诊断。\n"
                if payload.feynman_mode
                else ""
            )
            # Place active mode rules at the VERY TOP so they override default assistant habits
            mode_prefix = "\n\n".join(p for p in [feynman_instruction, study_instruction] if p)
            if mode_prefix:
                system_prompt = f"{mode_prefix}\n\n{base_prompt}\n{_INTELLIGENT_UI_GUIDE}"
            else:
                system_prompt = f"{base_prompt}\n{_INTELLIGENT_UI_GUIDE}"
            providers = get_providers()

            # Auto-detect quiz / test requests and emit a structured interactive QuizCard
            if _wants_interactive_quiz(payload.question):
                quiz_system = (
                    f"{system_prompt}\n"
                    "【重要】用户现在希望进行互动式测试/出题。请结合完整对话上下文判断当前考察的主题"
                    "（例如上一轮在聊 Python，就必须出 Python 题，不要跑题）。\n"
                    "严格输出如下 JSON 对象（3 道高质量单选题）：\n"
                    '{"intro":"一句简短鼓励开场白","title":"主题 · 随堂小测","subtitle":"共 3 题，全部作答后提交自动批改",'
                    '"open_prompt":"可选：仅当题目涉及原理/设计/较难易混淆时才填写一句简短追问（如：请用自己的话解释你选某题的原因），简单记忆题必须留空字符串",'
                    '"questions":[{"prompt":"题干","options":[{"key":"A","label":"选项A"},{"key":"B","label":"选项B"},'
                    '{"key":"C","label":"选项C"},{"key":"D","label":"选项D"}],"correct_key":"B","explanation":"简明解析"}]}'
                )
                try:
                    yield _sse_line({
                        "type": "meta",
                        "provider": "llm_strong",
                        "model": settings.llm_strong_model,
                        "citation_label": None,
                    })
                    raw_quiz = await providers.llm_strong.chat_json(
                        system_prompt=quiz_system,
                        user_prompt=payload.question,
                        history=hist,
                        temperature=0.3,
                    )
                    normalized = _normalize_quiz_payload(raw_quiz)
                    if normalized is not None:
                        intro = str(raw_quiz.get("intro", "好嘞，我为你准备了互动选择题，直接在卡片里作答即可：")).strip()
                        if intro:
                            yield _sse_line({"type": "delta", "text": intro})
                        yield _sse_line({"type": "ui_card", "kind": "quiz", "payload": normalized})
                        yield _sse_line({"type": "done"})
                        return
                except Exception:
                    # Fall through to normal streaming if structured quiz generation fails
                    pass

            sent_any = False
            try:
                yield _sse_line({
                    "type": "meta",
                    "provider": "llm_strong",
                    "model": settings.llm_strong_model,
                    "citation_label": None,
                })
                async for delta in providers.llm_strong.stream_chat_text(
                    system_prompt=system_prompt,
                    user_prompt=payload.question,
                    history=hist,
                    temperature=0.4,
                ):
                    sent_any = True
                    yield _sse_line({"type": "delta", "text": delta})
                yield _sse_line({"type": "done"})
                return
            except Exception:
                if sent_any:
                    yield _sse_line({"type": "done"})
                    return

        fallback = _local_persona_reply(payload)
        yield _sse_line({
            "type": "meta",
            "provider": fallback.provider,
            "model": fallback.model,
            "citation_label": fallback.citation_label,
        })
        text = fallback.answer
        step = 2
        for i in range(0, len(text), step):
            yield _sse_line({"type": "delta", "text": text[i : i + step]})
        yield _sse_line({"type": "done"})

    return StreamingResponse(
        event_generator(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )
