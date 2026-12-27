"""Builds the service from its settings. Tests build the same thing with fakes passed in."""
import os
from collections.abc import Callable
from dataclasses import dataclass, field
from datetime import datetime, timezone

import httpx

from app.briefs.service import BriefService
from app.cache.memory import MemoryBackend
from app.cache.port import Backend, Cached
from app.chat.service import ChatService, Rules
from app.clients.http import Upstream
from app.clients.identity import IdentityClient
from app.clients.marketplace import MarketplaceClient
from app.clients.settings import PlatformSettings
from app.config import Settings
from app.fill.service import FillService
from app.core.breaker import Breaker
from app.model.port import ChatModelPort
from app.model.providers.anthropic import AnthropicModel
from app.model.providers.gemini import GeminiModel
from app.model.stub import StubModel
from app.security.jwks import KeyStore
from app.security.principal import Authenticator
from app.store.port import Store
from app.store.sqlite import SqliteStore


@dataclass
class Container:
    auth: Authenticator
    chat: ChatService
    briefs: BriefService
    fill: FillService
    store: Store
    cache: Cached
    model: ChatModelPort
    http: httpx.AsyncClient
    rules: Rules
    clock: Callable[[], datetime]
    retention_days: int
    info: dict = field(default_factory=dict)  # provider and model, shown on the monitor page

    async def close(self) -> None:
        await self.http.aclose()
        await self.store.close()


def _backend(url: str) -> Backend:
    if url.startswith(("redis://", "rediss://")):
        from app.cache.redis_cache import RedisBackend
        return RedisBackend.from_url(url)
    return MemoryBackend()


def _model(s: Settings, http: httpx.AsyncClient) -> ChatModelPort:
    if s.provider in ("gemini", "anthropic"):
        if not s.provider_api_key:
            raise RuntimeError(f"AI_PROVIDER={s.provider} needs AI_PROVIDER_API_KEY")
        return (GeminiModel if s.provider == "gemini" else AnthropicModel)(http, s.provider_api_key, s.model_name)
    return StubModel()


async def build(s: Settings, *, http: httpx.AsyncClient | None = None, model: ChatModelPort | None = None,
                backend: Backend | None = None, store: Store | None = None,
                clock: Callable[[], datetime] = lambda: datetime.now(timezone.utc)) -> Container:
    http = http or httpx.AsyncClient()
    if store is None:
        os.makedirs(os.path.dirname(os.path.abspath(s.db_path)), exist_ok=True)
        store = await SqliteStore.open(s.db_path)
    cache = Cached(backend or _backend(s.cache_url))
    model = model or _model(s, http)
    identity = Upstream(http, "identity", s.identity_base_url, 1.0, Breaker())
    market = Upstream(http, "marketplace", s.marketplace_base_url, 1.0, Breaker())
    keys = KeyStore(identity, cache, s.jwks_ttl)
    markets = MarketplaceClient(market, cache, s.opportunity_ttl, s.budget_ttl)
    limits = PlatformSettings(identity, cache, s.internal_token, s.settings_ttl, s.daily_limit)
    rules = Rules(s.daily_limit, s.max_answer_chars, limits=limits)
    return Container(
        auth=Authenticator(keys, s.issuer, s.audience),
        chat=ChatService(store, model, markets, IdentityClient(identity, cache, s.internal_token, s.standing_ttl),
                         rules, clock),
        briefs=BriefService(store, model, markets, cache, rules, s.brief_ttl, clock),
        fill=FillService(store, model, markets, rules, clock),
        store=store, cache=cache, model=model, http=http, rules=rules, clock=clock,
        retention_days=s.retention_days, info={"provider": s.provider, "model": s.model_name})
