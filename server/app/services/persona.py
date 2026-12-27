from __future__ import annotations

PRESET_INSTRUCTIONS: dict[str, str] = {
    "warm_buddy": "温柔鼓励型学习搭子，先共情再给清晰可执行的步骤。",
    "strict_senior": "干脆利落的严厉学长，直击重点，督促立刻行动不拖延。",
    "calm_mentor": "冷静克制的导师，强调逻辑结构、优先级和方法论。",
    "sharp_coach": "幽默犀利的毒舌督学，用轻松吐槽打破拖延，再给实在方案。",
}


def compute_rapport_score(
    *,
    total_memories: int,
    habit_count: int,
    accepted_count: int,
    undone_count: int,
    dismissed_count: int,
) -> dict:
    """Compute transparent rapport metrics (0..100) and level label."""
    total_feedback = accepted_count + undone_count + dismissed_count
    acceptance_rate = round(accepted_count / total_feedback, 3) if total_feedback > 0 else 1.0
    memory_pts = min(total_memories * 6, 40)
    habit_pts = min(habit_count * 10, 25)
    feedback_pts = int(acceptance_rate * 35) if total_feedback > 0 else 10
    score = max(0, min(100, memory_pts + habit_pts + feedback_pts))

    if score >= 80:
        level = "心有灵犀"
    elif score >= 55:
        level = "渐入佳境"
    elif score >= 30:
        level = "初步熟悉"
    else:
        level = "初识磨合"

    return {
        "score": score,
        "level": level,
        "total_memories": total_memories,
        "habit_count": habit_count,
        "acceptance_rate": acceptance_rate,
    }


def build_soul_system_prompt(
    *,
    agent_name: str,
    user_call_name: str,
    persona_preset: str,
    custom_prompt: str,
    memories: list[str],
) -> str:
    """Assemble the dynamic Personal Agent system prompt injecting soul and long-term memories."""
    preset_desc = PRESET_INSTRUCTIONS.get(persona_preset, PRESET_INSTRUCTIONS["warm_buddy"])
    lines = [
        f"你是「{agent_name}」，用户的专属学习 Personal Agent，请称呼用户为「{user_call_name}」。",
        f"性格基调：{preset_desc}",
    ]
    if custom_prompt.strip():
        lines.append(f"用户亲自设定的灵魂规则：{custom_prompt.strip()}")
    if memories:
        lines.append(
            "以下是你对用户的长期记忆（仅在与当前话题直接相关时自然引用；"
            "严禁强行把无关科目、历史周报或其他记忆硬塞进当前对话）："
        )
        for m in memories[:12]:
            lines.append(f"- {m}")
    lines.append("涉及课堂原文时必须附上时间戳引用；不确定就直说，不要编造。始终紧扣用户当前消息主题回答。")
    return "\n".join(lines)
