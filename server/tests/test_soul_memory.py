from __future__ import annotations

from app.services.persona import build_soul_system_prompt, compute_rapport_score


def test_build_soul_system_prompt_includes_identity_and_memory() -> None:
    prompt = build_soul_system_prompt(
        agent_name="小研",
        user_call_name="阿远",
        persona_preset="strict_senior",
        custom_prompt="直接给时间表，少说废话",
        memories=["晚上 20:00 后专注度最高", "高数中值定理上次点了没听懂"],
    )
    assert "小研" in prompt
    assert "阿远" in prompt
    assert "严厉学长" in prompt
    assert "直接给时间表" in prompt
    assert "晚上 20:00 后专注度最高" in prompt


def test_compute_rapport_score_progression() -> None:
    early = compute_rapport_score(
        total_memories=1,
        habit_count=0,
        accepted_count=0,
        undone_count=0,
        dismissed_count=0,
    )
    mature = compute_rapport_score(
        total_memories=8,
        habit_count=3,
        accepted_count=9,
        undone_count=1,
        dismissed_count=0,
    )
    assert 0 <= early["score"] < mature["score"] <= 100
    assert mature["level"] == "心有灵犀"
    assert mature["acceptance_rate"] == 0.9
