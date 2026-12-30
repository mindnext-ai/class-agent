from __future__ import annotations

from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

from app.core.config import Settings, get_settings
from app.providers.asr_dashscope import DashScopeASRProvider
from app.providers.asr_local_offline import LocalOfflineASRProvider
from app.providers.llm_openai import (
    OpenAICompatibleEmbeddingProvider,
    OpenAICompatibleLLMProvider,
)
from app.providers.storage_oss import AliyunOSSStorageProvider


@dataclass(slots=True)
class ProviderRegistry:
    asr: DashScopeASRProvider
    asr_local: LocalOfflineASRProvider
    llm_fast: OpenAICompatibleLLMProvider
    llm_strong: OpenAICompatibleLLMProvider
    embedding: OpenAICompatibleEmbeddingProvider
    storage: AliyunOSSStorageProvider


def build_providers(settings: Settings) -> ProviderRegistry:
    asr = DashScopeASRProvider(
        api_key=settings.asr_api_key,
        realtime_model=settings.asr_realtime_model,
        offline_model=settings.asr_offline_model,
    )
    server_root = Path(__file__).resolve().parent.parent.parent
    local_dir = Path(settings.asr_local_model_dir)
    if not local_dir.is_absolute():
        local_dir = server_root / local_dir
    # Fallback cleanly to bundled Paraformer-zh if FireRedASR2-CTC isn't downloaded yet.
    if not (local_dir / "tokens.txt").exists():
        fallback_dir = server_root / "models" / "asr" / "sherpa-onnx-paraformer-zh-2023-09-14"
        if (fallback_dir / "tokens.txt").exists():
            local_dir = fallback_dir
    asr_local = LocalOfflineASRProvider(
        model_dir=local_dir,
        num_threads=settings.asr_local_num_threads,
        use_int8=settings.asr_local_use_int8,
    )
    llm_fast = OpenAICompatibleLLMProvider(
        base_url=settings.llm_fast_base_url,
        api_key=settings.llm_fast_api_key,
        model_name=settings.llm_fast_model,
        model_pool=settings.fast_model_pool(),
        timeout_sec=settings.llm_fast_timeout_sec,
    )
    llm_strong = OpenAICompatibleLLMProvider(
        base_url=settings.llm_strong_base_url,
        api_key=settings.llm_strong_api_key,
        model_name=settings.llm_strong_model,
        model_pool=settings.strong_model_pool(),
        timeout_sec=settings.llm_strong_timeout_sec,
    )
    embedding = OpenAICompatibleEmbeddingProvider(
        base_url=settings.embedding_base_url,
        api_key=settings.embedding_api_key,
        model_name=settings.embedding_model,
        dim=settings.embedding_dim,
    )
    storage = AliyunOSSStorageProvider(
        endpoint=settings.oss_endpoint,
        bucket_name=settings.oss_bucket,
        access_key_id=settings.oss_access_key_id,
        access_key_secret=settings.oss_access_key_secret,
        default_expire_sec=settings.oss_signed_url_expire_sec,
    )
    return ProviderRegistry(
        asr=asr,
        asr_local=asr_local,
        llm_fast=llm_fast,
        llm_strong=llm_strong,
        embedding=embedding,
        storage=storage,
    )


@lru_cache
def get_providers() -> ProviderRegistry:
    return build_providers(get_settings())
