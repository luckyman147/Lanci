"""The cache every lookup goes through.

`Backend` is the storage (memory, or Redis when several copies of the service run). `Cached` adds what the
callers need: JSON values, a lifetime, one load at a time per key (many requests asking for the same thing
share one upstream call) and hit/miss counters shown on /healthz.
"""
import asyncio
import json
from collections.abc import Awaitable, Callable
from typing import Any, Protocol


class Backend(Protocol):
    async def get(self, key: str) -> str | None: ...

    async def set(self, key: str, value: str, ttl: float) -> None: ...

    async def delete(self, key: str) -> None: ...


class Cached:
    PREFIX = "lanci:ai:"

    def __init__(self, backend: Backend):
        self.backend = backend
        self.hits = 0
        self.misses = 0
        self._inflight: dict[str, asyncio.Future] = {}

    async def json(self, key: str, ttl: float, loader: Callable[[], Awaitable[Any]]) -> Any:
        """The cached value, or the loader's answer (stored for `ttl` seconds). None and errors are not stored."""
        key = self.PREFIX + key
        raw = await self.backend.get(key)
        if raw is not None:
            self.hits += 1
            return json.loads(raw)
        pending = self._inflight.get(key)
        if pending is not None:
            return await asyncio.shield(pending)
        future = asyncio.get_running_loop().create_future()
        self._inflight[key] = future
        self.misses += 1
        try:
            value = await loader()
            if value is not None:
                await self.backend.set(key, json.dumps(value), ttl)
            future.set_result(value)
            return value
        except Exception as error:
            future.set_exception(error)
            future.exception()  # nobody else may be waiting: mark it as seen
            raise
        finally:
            self._inflight.pop(key, None)

    async def forget(self, key: str) -> None:
        await self.backend.delete(self.PREFIX + key)

    def stats(self) -> dict[str, int]:
        return {"hits": self.hits, "misses": self.misses}
