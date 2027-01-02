"""Validate untrusted planning and assessment data before exposing it to the app."""
from __future__ import annotations

from typing import Any, Literal, Optional

from pydantic import BaseModel, ConfigDict, Field, field_validator


class StrictPlanModel(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True, strict=True)


class PlanRequest(StrictPlanModel):
    instructions: str = Field(min_length=1, max_length=1400)
    snapshot: str = Field(min_length=1, max_length=1800)


class ProposedStep(StrictPlanModel):
    tool: Literal["summarize_recording", "extract_assignments", "schedule_review", "generate_quiz"]
    # All arguments, IDs, authorization and confidence belong to the device.
    params: dict[str, Any] = Field(default_factory=dict, max_length=0)


class ProposedGoal(StrictPlanModel):
    type: Literal["ORGANIZE", "REVIEW"]
    title: str = Field(min_length=1, max_length=128)
    reason: str = Field(min_length=1, max_length=180)
    steps: list[ProposedStep] = Field(min_length=2, max_length=5)

    @field_validator("steps")
    @classmethod
    def validate_unique_steps(cls, steps: list[ProposedStep]) -> list[ProposedStep]:
        if len({s.tool for s in steps}) != len(steps):
            raise ValueError("Repeated plan step")
        return steps


class ProposedPlan(StrictPlanModel):
    goals: list[ProposedGoal] = Field(min_length=1, max_length=1)


def normalize_quiz_payload(raw: dict[str, Any]) -> Optional[dict[str, Any]]:
    raw_qs = raw.get("questions")
    if not isinstance(raw_qs, list) or not raw_qs:
        return None
    normalized_qs: list[dict[str, Any]] = []
    for item in raw_qs[:5]:
        if not isinstance(item, dict):
            continue
        prompt = item.get("prompt")
        options_raw = item.get("options")
        answer = item.get("correct_key")
        if not isinstance(prompt, str) or not prompt.strip() or not isinstance(answer, str):
            continue
        if not isinstance(options_raw, list) or not 2 <= len(options_raw) <= 4:
            continue
        options: list[dict[str, str]] = []
        for opt_idx, opt in enumerate(options_raw):
            default_key = chr(ord("A") + opt_idx)
            key = opt.get("key", default_key) if isinstance(opt, dict) else default_key
            label = opt.get("label") if isinstance(opt, dict) else opt
            if not isinstance(key, str) or not isinstance(label, str) or not label.strip():
                break
            key = key.strip().upper()
            if key not in {"A", "B", "C", "D"}:
                break
            options.append({"key": key, "label": label.strip()})
        keys = {o["key"] for o in options}
        correct_key = answer.strip().upper()
        if len(keys) != len(options_raw) or correct_key not in keys:
            continue
        idx = len(normalized_qs) + 1
        normalized_qs.append({
            "id": f"q{idx}",
            "index": idx,
            "prompt": prompt.strip(),
            "options": options,
            "correct_key": correct_key,
            "explanation": str(item.get("explanation", "请结合定义与条件再核对一遍。")).strip(),
        })
    if not normalized_qs:
        return None
    open_prompt = str(raw.get("open_prompt", "")).strip()
    return {
        "title": str(raw.get("title", "随堂小测")).strip() or "随堂小测",
        "subtitle": f"共 {len(normalized_qs)} 题，全部作答后提交自动批改",
        "questions": normalized_qs,
        "open_prompt": open_prompt if open_prompt else None,
    }
