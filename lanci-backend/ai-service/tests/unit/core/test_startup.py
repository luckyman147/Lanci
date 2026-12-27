"""The service built from its environment, the way it starts in Compose."""
import pytest
from fastapi.testclient import TestClient

from app.cache.memory import MemoryBackend
from app.config import Settings, get_settings
from app.main import create_app
from app.model.providers.anthropic import AnthropicModel
from app.model.providers.gemini import GeminiModel
from app.wiring import _backend, _model, build


@pytest.fixture(autouse=True)
def env(monkeypatch, tmp_path):
    monkeypatch.setenv("AI_DB_PATH", str(tmp_path / "data" / "ai.sqlite3"))
    monkeypatch.delenv("AI_PROVIDER", raising=False)
    get_settings.cache_clear()
    yield
    get_settings.cache_clear()


def test_starts_from_the_environment_with_the_local_model_and_a_memory_cache(tmp_path):
    with TestClient(create_app()) as client:
        assert client.get("/healthz").json() == {"status": "ok", "model": "stub", "cache": {"hits": 0, "misses": 0}}
        assert client.get("/api/v1/ai/usage").status_code == 401
    assert (tmp_path / "data" / "ai.sqlite3").exists()


def test_settings_read_the_platform_wide_names_too(monkeypatch):
    monkeypatch.setenv("LANCI_INTERNAL_TOKEN", "shared")
    monkeypatch.setenv("LANCI_IDENTITY_BASE_URL", "http://identity:8081")
    s = Settings()
    assert (s.internal_token, s.identity_base_url, s.daily_limit) == ("shared", "http://identity:8081", 30)


async def test_the_real_providers_need_their_key():
    for provider in ("gemini", "anthropic"):
        with pytest.raises(RuntimeError, match=provider):
            _model(Settings(provider=provider, provider_api_key=""), None)
    m = _model(Settings(provider="anthropic", provider_api_key="k", model_name="claude-x"), None)
    assert isinstance(m, AnthropicModel) and m.name == "claude-x"
    g = _model(Settings(provider="gemini", provider_api_key="k"), None)
    assert isinstance(g, GeminiModel) and g.name == "gemini-2.5-flash"


async def test_cache_backend_follows_the_url(monkeypatch):
    assert isinstance(_backend("memory"), MemoryBackend)
    made = []
    monkeypatch.setattr("app.cache.redis_cache.RedisBackend.from_url", classmethod(lambda cls, url: made.append(url)))
    _backend("redis://cache:6379/0")
    assert made == ["redis://cache:6379/0"]
    c = await build(Settings(db_path=str(get_settings().db_path)))
    await c.close()
