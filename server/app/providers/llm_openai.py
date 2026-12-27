from __future__ import annotations

from collections.abc import AsyncIterator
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
        timeout_sec: int = 30,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.api_key = api_key
        self.model_name = model_name
        self.timeout_sec = timeout_sec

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
        payload = {
            "model": self.model_name,
            "temperature": temperature,
            "messages": messages,
        }
        timeout = httpx.Timeout(connect=10.0, read=float(self.timeout_sec), write=15.0, pool=10.0)
        async with httpx.AsyncClient(timeout=timeout) as client:
            resp = await client.post(
                f"{self.base_url}/chat/completions",
                headers=self._headers(),
                json=payload,
            )
            resp.raise_for_status()
            data = resp.json()
        return data["choices"][0]["message"]["content"]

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
        payload = {
            "model": self.model_name,
            "temperature": temperature,
            "stream": True,
            "messages": messages,
        }
        timeout = httpx.Timeout(connect=10.0, read=45.0, write=15.0, pool=10.0)
        async with httpx.AsyncClient(timeout=timeout) as client:
            async with client.stream(
                "POST",
                f"{self.base_url}/chat/completions",
                headers=self._headers(),
                json=payload,
            ) as resp:
                resp.raise_for_status()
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
                        yield text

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
