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
    include_memories: bool = True,
    max_memories: int = 3,
) -> str:
    """Assemble the Personal Agent system prompt with strict priority and scoped memory injection."""
    preset_desc = PRESET_INSTRUCTIONS.get(persona_preset, PRESET_INSTRUCTIONS["warm_buddy"])
    lines = [
        "【硬规则 · 最高优先级】先直接回答用户当前的问题。状态看板、规划、统计、作业提醒只在用户明确问到相关话题时出现，禁止主动附带。",
        f"你是「{agent_name}」，用户的专属学习 Personal Agent，请称呼用户为「{user_call_name}」。",
        f"性格基调：{preset_desc}",
    ]
    if custom_prompt.strip():
        lines.append(f"用户亲自设定的灵魂规则：{custom_prompt.strip()}")
    if include_memories and memories:
        capped = [m for m in memories if m.strip()][:max_memories]
        if capped:
            lines.append("简短偏好记忆（仅在确实相关时自然参考，严禁硬塞无关课程或周报）：")
            for m in capped:
                lines.append(f"- {m}")
    lines.append(
        "【输出规范】\n"
        "- 多项对比优先使用标准 Markdown 表格（每行严格以 `|` 开头和结尾，含 `|---|---|` 分隔行）或 ```openui Table 组件；\n"
        "- 数学公式统一用标准 LaTeX（行内 `$...$`，独立公式 `$$...$$`，分式优先 `\\frac{分子}{分母}`）；\n"
        "- 保证 `**加粗**` 成对闭合，避免多余裸露的 `---`；不确定就直说，不要编造。始终紧扣用户当前消息主题回答。"
    )
    return "\n".join(lines)
