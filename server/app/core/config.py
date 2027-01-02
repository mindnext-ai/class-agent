from __future__ import annotations

from functools import lru_cache
from typing import List

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_env: str = "development"
    app_name: str = "Class Agent API"
    cors_origins: List[str] = ["https://api.classagent.example"]

    # Database
    database_url: str = "postgresql+asyncpg://class_agent:class_agent_dev@localhost:5432/class_agent"

    # Auth (required from environment; validated fail-fast at startup)
    jwt_secret_key: str = ""
    jwt_algorithm: str = "HS256"
    jwt_expire_minutes: int = 60 * 24 * 7

    # OSS
    oss_endpoint: str = ""
    oss_bucket: str = ""
    oss_access_key_id: str = ""
    oss_access_key_secret: str = ""
    oss_signed_url_expire_sec: int = 6 * 3600

    # ASR (DashScope + Local Offline sherpa-onnx Paraformer-zh)
    asr_provider: str = "dashscope"
    asr_api_key: str = ""
    asr_realtime_model: str = "paraformer-realtime-v2"
    asr_offline_model: str = "paraformer-v2"
    asr_local_model_dir: str = "models/asr/sherpa-onnx-paraformer-zh-2023-09-14"
    asr_local_num_threads: int = 4
    asr_local_use_int8: bool = True

    # LLM_FAST (OpenAI-compatible) — everyday QA / chat Flash pool
    llm_fast_base_url: str = ""
    llm_fast_api_key: str = ""
    llm_fast_model: str = "agnes"
    llm_fast_models: str = ""
    llm_fast_timeout_sec: int = 20

    # LLM_STRONG (OpenAI-compatible) — quizzes, planning, OpenUI dashboards Pro pool
    llm_strong_base_url: str = ""
    llm_strong_api_key: str = ""
    llm_strong_model: str = "agnes"
    llm_strong_models: str = ""
    llm_strong_timeout_sec: int = 60

    # Embedding (OpenAI-compatible)
    embedding_base_url: str = ""
    embedding_api_key: str = ""
    embedding_model: str = "text-embedding-v3"
    embedding_dim: int = 1024

    # Environment Lock (restrict backend to authorized local/server machines & hosts)
    env_lock_enabled: bool = True
    env_lock_allowed_fingerprints: str = ""
    env_lock_allowed_hosts: str = "127.0.0.1,localhost,::1,10.0.2.2"

    # RAG
    rag_min_score: float = 0.35
    rag_top_k: int = 6

    @staticmethod
    def _parse_pool(raw_csv: str, fallback: str) -> list[str]:
        items = [m.strip() for m in raw_csv.split(",") if m.strip()]
        return items if items else ([fallback.strip()] if fallback.strip() else [])

    def fast_model_pool(self) -> list[str]:
        return self._parse_pool(self.llm_fast_models, self.llm_fast_model)

    def strong_model_pool(self) -> list[str]:
        return self._parse_pool(self.llm_strong_models, self.llm_strong_model)

    def allowed_fingerprints(self) -> list[str]:
        return [x.strip() for x in self.env_lock_allowed_fingerprints.split(",") if x.strip()]

    def allowed_hosts(self) -> list[str]:
        return [x.strip().lower() for x in self.env_lock_allowed_hosts.split(",") if x.strip()]

    def is_local_asr_ready(self) -> bool:
        from pathlib import Path
        p = Path(self.asr_local_model_dir)
        if not p.is_absolute():
            p = Path(__file__).resolve().parent.parent.parent / p
        return (p / "tokens.txt").exists() and any(p.glob("*.onnx"))

    def validate_security(self) -> None:
        secret = self.jwt_secret_key.strip()
        insecure_placeholders = {
            "",
            "dev-insecure-secret-change-in-production",
            "change_me_to_a_long_random_secret",
            "secret",
        }
        if secret in insecure_placeholders or len(secret) < 16:
            raise RuntimeError(
                "JWT_SECRET_KEY must be set via environment to a non-placeholder secret of at least 16 characters."
            )
        if any(origin.strip() == "*" for origin in self.cors_origins):
            raise RuntimeError(
                "CORS_ORIGINS must not contain wildcard '*' when credentials are enabled."
            )

    def public_ai_summary(self) -> dict:
        """Non-sensitive summary of active AI providers for health checks."""
        return {
            "asr_provider": self.asr_provider,
            "asr_realtime_model": self.asr_realtime_model,
            "asr_offline_model": self.asr_offline_model,
            "asr_local_model_dir": self.asr_local_model_dir,
            "asr_local_ready": self.is_local_asr_ready(),
            "llm_fast_model": self.llm_fast_model,
            "llm_fast_models": self.fast_model_pool(),
            "llm_strong_model": self.llm_strong_model,
            "llm_strong_models": self.strong_model_pool(),
            "embedding_model": self.embedding_model,
            "embedding_dim": self.embedding_dim,
            "oss_configured": bool(self.oss_bucket and self.oss_endpoint),
        }


@lru_cache
def get_settings() -> Settings:
    return Settings()
