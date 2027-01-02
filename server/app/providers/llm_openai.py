from __future__ import annotations

from collections.abc import AsyncIterator
import itertools
import json
import re
from typing import Any

import httpx

from app.providers.base import EmbeddingProvider, LLMProvider

_JSON_BLOCK_RE = re.compile(r"```(?:json)?\s*(\{.*?\}|\[.*?\])\s*```", re.DOTALL)


def _extract_json_object(raw: str) -> dict[str, Any]:
    text = raw.strip()
    match = _JSON_BLOCK_RE.search(text)
    if match:
        text = match.group(1)
    parsed = json.loads(text)
    if not isinstance(parsed, dict):
        raise ValueError("Expected top-level JSON object")
    return parsed


class OpenAICompatibleLLMProvider(LLMProvider):
    """Configurable OpenAI-compatible provider (supports free model `agnes` and any swap-in)."""

    def __init__(
        self,
        *,
        base_url: str,
        api_key: str,
        model_name: str,
        model_pool: list[str] | None = None,
        timeout_sec: int = 30,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.api_key = api_key
        pool = [m.strip() for m in (model_pool or []) if m.strip()]
        self.model_pool = pool if pool else [model_name]
        self.model_name = self.model_pool[0]
        self.last_model = self.model_name
        self.timeout_sec = timeout_sec
        self._rr = itertools.count()

    def _model_order(self) -> list[str]:
        """Round-robin starting point with remaining models in the pool as failover order."""
        n = len(self.model_pool)
        if n <= 1:
            return list(self.model_pool)
        start = next(self._rr) % n
        return self.model_pool[start:] + self.model_pool[:start]

    def peek_next_model(self) -> str:
        return self.last_model

    def _headers(self) -> dict[str, str]:
        return {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
        }

    async def chat_text(
        self,
        *,
        system_prompt: str,
        user_prompt: str,
        history: list[dict[str, str]] | None = None,
        temperature: float = 0.2,
    ) -> str:
        if not self.base_url or not self.api_key:
            raise RuntimeError(f"LLM provider '{self.model_name}' is not configured")
        messages: list[dict[str, str]] = [{"role": "system", "content": system_prompt}]
        if history:
            messages.extend(history)
        messages.append({"role": "user", "content": user_prompt})
        timeout = httpx.Timeout(connect=6.0, read=float(min(self.timeout_sec, 18)), write=15.0, pool=8.0)
        last_err: Exception | None = None
        async with httpx.AsyncClient(timeout=timeout) as client:
            for model in self._model_order():
                payload = {
                    "model": model,
                    "temperature": temperature,
                    "messages": messages,
                }
                try:
                    resp = await client.post(
                        f"{self.base_url}/chat/completions",
                        headers=self._headers(),
                        json=payload,
                    )
                    resp.raise_for_status()
                    data = resp.json()
                    self.last_model = model
                    return data["choices"][0]["message"]["content"]
                except Exception as exc:
                    last_err = exc
        raise last_err or RuntimeError("All models in pool failed")

    async def stream_chat_text(
        self,
        *,
        system_prompt: str,
        user_prompt: str,
        history: list[dict[str, str]] | None = None,
        temperature: float = 0.2,
    ) -> AsyncIterator[str]:
        if not self.base_url or not self.api_key:
            raise RuntimeError(f"LLM provider '{self.model_name}' is not configured")
        messages: list[dict[str, str]] = [{"role": "system", "content": system_prompt}]
        if history:
            messages.extend(history)
        messages.append({"role": "user", "content": user_prompt})
        timeout = httpx.Timeout(connect=6.0, read=18.0, write=15.0, pool=8.0)
        last_err: Exception | None = None
        async with httpx.AsyncClient(timeout=timeout) as client:
            for model in self._model_order():
                sent_any = False
                payload = {
                    "model": model,
                    "temperature": temperature,
                    "stream": True,
                    "messages": messages,
                }
                try:
                    async with client.stream(
                        "POST",
                        f"{self.base_url}/chat/completions",
                        headers=self._headers(),
                        json=payload,
                    ) as resp:
                        resp.raise_for_status()
                        self.last_model = model
                        async for line in resp.aiter_lines():
                            if not line or not line.startswith("data:"):
                                continue
                            data_str = line[5:].strip()
                            if data_str == "[DONE]":
                                break
                            try:
                                chunk = json.loads(data_str)
                            except json.JSONDecodeError:
                                continue
                            choices = chunk.get("choices") or []
                            if not choices:
                                continue
                            delta = choices[0].get("delta") or {}
                            text = delta.get("content")
                            if text:
                                sent_any = True
                                yield text
                    return
                except Exception as exc:
                    last_err = exc
                    if sent_any:
                        raise RuntimeError(f"Upstream stream interrupted: {exc}") from exc
        raise last_err or RuntimeError("All models in pool failed")

    async def stream_chat_with_tools(
        self,
        *,
        system_prompt: str,
        user_prompt: str,
        tools: list[dict[str, Any]],
        tool_executor: Any,
        history: list[dict[str, str]] | None = None,
        temperature: float = 0.3,
    ) -> AsyncIterator[str]:
        """Run one non-stream tool-check round when tools are provided, then stream the final reply."""
        if not self.base_url or not self.api_key:
            raise RuntimeError(f"LLM provider '{self.model_name}' is not configured")
        messages: list[dict[str, Any]] = [{"role": "system", "content": system_prompt}]
        if history:
            messages.extend(history)
        messages.append({"role": "user", "content": user_prompt})
        timeout = httpx.Timeout(connect=6.0, read=18.0, write=15.0, pool=8.0)
        last_err: Exception | None = None
        async with httpx.AsyncClient(timeout=timeout) as client:
            for model in self._model_order():
                sent_any = False
                try:
                    check_payload: dict[str, Any] = {
                        "model": model,
                        "temperature": temperature,
                        "messages": list(messages),
                        "tools": tools,
                        "tool_choice": "auto",
                    }
                    resp = await client.post(
                        f"{self.base_url}/chat/completions",
                        headers=self._headers(),
                        json=check_payload,
                    )
                    resp.raise_for_status()
                    self.last_model = model
                    choice_msg = resp.json()["choices"][0]["message"]
                    tool_calls = choice_msg.get("tool_calls") or []
                    if not tool_calls:
                        content = choice_msg.get("content") or ""
                        if content:
                            for i in range(0, len(content), 6):
                                sent_any = True
                                yield content[i : i + 6]
                        return

                    call_messages = list(messages)
                    call_messages.append(choice_msg)
                    for tc in tool_calls:
                        fn = tc.get("function") or {}
                        name = str(fn.get("name", ""))
                        try:
                            args = json.loads(fn.get("arguments") or "{}")
                        except json.JSONDecodeError:
                            args = {}
                        result_obj = tool_executor(name, args)
                        call_messages.append({
                            "role": "tool",
                            "tool_call_id": tc.get("id", ""),
                            "content": json.dumps(result_obj, ensure_ascii=False),
                        })

                    final_payload: dict[str, Any] = {
                        "model": model,
                        "temperature": temperature,
                        "stream": True,
                        "messages": call_messages,
                    }
                    async with client.stream(
                        "POST",
                        f"{self.base_url}/chat/completions",
                        headers=self._headers(),
                        json=final_payload,
                    ) as sresp:
                        sresp.raise_for_status()
                        async for line in sresp.aiter_lines():
                            if not line or not line.startswith("data:"):
                                continue
                            data_str = line[5:].strip()
                            if data_str == "[DONE]":
                                break
                            try:
                                chunk = json.loads(data_str)
                            except json.JSONDecodeError:
                                continue
                            choices = chunk.get("choices") or []
                            if not choices:
                                continue
                            delta = choices[0].get("delta") or {}
                            text = delta.get("content")
                            if text:
                                sent_any = True
                                yield text
                    return
                except Exception as exc:
                    last_err = exc
                    if sent_any:
                        raise RuntimeError(f"Upstream stream interrupted: {exc}") from exc
        raise last_err or RuntimeError("All models in pool failed")

    async def chat_json(
        self,
        *,
        system_prompt: str,
        user_prompt: str,
        history: list[dict[str, str]] | None = None,
        temperature: float = 0.1,
    ) -> dict[str, Any]:
        raw = await self.chat_text(
            system_prompt=f"{system_prompt}\n必须只输出合法 JSON 对象，不要附加解释文本。",
            user_prompt=user_prompt,
            history=history,
            temperature=temperature,
        )
        try:
            return _extract_json_object(raw)
        except (json.JSONDecodeError, ValueError):
            repaired = await self.chat_text(
                system_prompt="你是 JSON 修复助手。将用户提供的文本修复为严格合法的 JSON 对象，只输出 JSON。",
                user_prompt=raw,
                temperature=0.0,
            )
            return _extract_json_object(repaired)


class OpenAICompatibleEmbeddingProvider(EmbeddingProvider):
    def __init__(
        self,
        *,
        base_url: str,
        api_key: str,
        model_name: str,
        dim: int,
        timeout_sec: int = 30,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.api_key = api_key
        self.model_name = model_name
        self.dim = dim
        self.timeout_sec = timeout_sec

    async def embed_texts(self, texts: list[str]) -> list[list[float]]:
        if not texts:
            return []
        if not self.base_url or not self.api_key:
            raise RuntimeError(f"Embedding provider '{self.model_name}' is not configured")
        headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
        }
        payload: dict[str, Any] = {
            "model": self.model_name,
            "input": texts,
            "dimensions": self.dim,
        }
        async with httpx.AsyncClient(timeout=self.timeout_sec) as client:
            resp = await client.post(
                f"{self.base_url}/embeddings",
                headers=headers,
                json=payload,
            )
            resp.raise_for_status()
            data = resp.json()
        return [item["embedding"] for item in sorted(data["data"], key=lambda x: x["index"])]
