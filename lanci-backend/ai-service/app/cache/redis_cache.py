"""Redis cache, for when several copies of the service must share answers. It never makes a request fail:
if Redis is down, every read is a miss and every write is skipped (the service is just slower)."""
import logging

log = logging.getLogger("lanci.ai.cache")


class RedisBackend:
    def __init__(self, client):
        self._client = client

    @classmethod
    def from_url(cls, url: str) -> "RedisBackend":
        from redis import asyncio as aioredis  # imported here: only needed when AI_CACHE_URL is a redis:// url

        return cls(aioredis.from_url(url, decode_responses=True, socket_timeout=0.5, socket_connect_timeout=0.5))

    async def get(self, key: str) -> str | None:
        try:
            return await self._client.get(key)
        except Exception as error:  # noqa: BLE001 - a cache must never break a request
            log.warning("cache read failed: %s", type(error).__name__)
            return None

    async def set(self, key: str, value: str, ttl: float) -> None:
        try:
            await self._client.set(key, value, px=max(1, int(ttl * 1000)))
        except Exception as error:  # noqa: BLE001
            log.warning("cache write failed: %s", type(error).__name__)

    async def delete(self, key: str) -> None:
        try:
            await self._client.delete(key)
        except Exception as error:  # noqa: BLE001
            log.warning("cache delete failed: %s", type(error).__name__)
