"""The few values staff tune in the back office, read from identity-service (internal endpoint, short cache).
When identity cannot answer, the value from this service's own environment is used: the assistant never stops
because a settings page is down."""
from app.cache.port import Cached
from app.clients.http import Upstream
from app.core.errors import UpstreamUnavailable

KEY = "ai.dailyLimit"


class PlatformSettings:
    def __init__(self, upstream: Upstream, cache: Cached, internal_token: str, ttl: float, fallback_limit: int):
        self._up, self._cache, self._token, self._ttl = upstream, cache, internal_token, ttl
        self._fallback = fallback_limit

    async def daily_limit(self) -> int:
        async def load():
            return await self._up.get_json("/api/v1/internal/settings", headers={"X-Internal-Token": self._token})

        try:
            values = await self._cache.json("settings", self._ttl, load)
        except UpstreamUnavailable:
            return self._fallback
        value = values.get(KEY) if isinstance(values, dict) else None
        return value if isinstance(value, int) and value >= 1 else self._fallback
