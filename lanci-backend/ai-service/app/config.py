"""Settings, all from the environment (AI_* names; the shared ones keep their platform-wide name)."""
from functools import lru_cache

from pydantic import AliasChoices, Field
from pydantic_settings import BaseSettings, SettingsConfigDict


def _env(*names: str, default):
    return Field(default=default, validation_alias=AliasChoices(*names))


class Settings(BaseSettings):
    model_config = SettingsConfigDict(extra="ignore", populate_by_name=True)

    port: int = _env("PORT", "AI_PORT", default=8084)
    # who we trust and who we ask
    identity_base_url: str = _env("AI_IDENTITY_BASE_URL", "LANCI_IDENTITY_BASE_URL", default="http://localhost:8081")
    marketplace_base_url: str = _env("AI_MARKETPLACE_BASE_URL", "LANCI_MARKETPLACE_BASE_URL",
                                     default="http://localhost:8083")
    internal_token: str = _env("AI_INTERNAL_TOKEN", "LANCI_INTERNAL_TOKEN", default="")
    issuer: str = _env("AI_AUTH_ISSUER", "LANCI_AUTH_ISSUER", default="https://auth.lanci.tn")
    audience: str = _env("AI_AUTH_AUDIENCE", "LANCI_AUTH_AUDIENCE", default="lanci-api")
    # the model provider: "gemini" (the one LANCI uses), "anthropic", or "stub" which answers locally (development, tests)
    provider: str = _env("AI_PROVIDER", default="stub")
    provider_api_key: str = _env("AI_PROVIDER_API_KEY", default="")
    model_name: str = _env("AI_MODEL", default="gemini-2.5-flash")
    # service discovery: the Consul address (empty = not registered) and the address others reach us at
    consul_url: str = _env("AI_CONSUL_URL", "LANCI_DISCOVERY_CONSUL_URL", default="")
    service_address: str = _env("AI_SERVICE_ADDRESS", "LANCI_DISCOVERY_ADDRESS", default="")
    # storage and cache ("memory" or a redis:// url)
    db_path: str = _env("AI_DB_PATH", default="./data/ai.sqlite3")
    cache_url: str = _env("AI_CACHE_URL", default="memory")
    # rules
    daily_limit: int = _env("AI_DAILY_LIMIT", default=30)
    max_answer_chars: int = _env("AI_MAX_ANSWER_CHARS", default=3000)
    retention_days: int = _env("AI_RETENTION_DAYS", default=90)
    # cache lifetimes in seconds
    jwks_ttl: int = _env("AI_JWKS_TTL", default=600)
    standing_ttl: int = _env("AI_STANDING_TTL", default=60)
    opportunity_ttl: int = _env("AI_OPPORTUNITY_TTL", default=60)
    budget_ttl: int = _env("AI_BUDGET_TTL", default=300)
    brief_ttl: int = _env("AI_BRIEF_TTL", default=3600)
    settings_ttl: int = _env("AI_SETTINGS_TTL", default=60)


@lru_cache
def get_settings() -> Settings:
    return Settings()
