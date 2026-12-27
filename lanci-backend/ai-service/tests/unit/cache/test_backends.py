import pytest

from app.cache.memory import MemoryBackend
from app.cache.redis_cache import RedisBackend


async def test_memory_backend_drops_the_oldest_entries_first():
    b = MemoryBackend(max_items=2)
    for k in "abc":
        await b.set(k, k.upper(), 60)
    assert [await b.get(k) for k in "abc"] == [None, "B", "C"]
    await b.delete("b")
    await b.delete("zzz")
    assert await b.get("b") is None


class FakeRedis:
    def __init__(self, broken=False):
        self.data, self.broken = {}, broken

    async def get(self, key):
        self._check()
        return self.data.get(key)

    async def set(self, key, value, px):
        self._check()
        self.data[key] = (value, px)

    async def delete(self, key):
        self._check()
        self.data.pop(key, None)

    def _check(self):
        if self.broken:
            raise ConnectionError("redis down")


async def test_redis_backend_stores_with_a_lifetime_in_milliseconds():
    client = FakeRedis()
    b = RedisBackend(client)
    await b.set("k", "v", 1.5)
    assert client.data["k"] == ("v", 1500)
    client.data["k"] = "v"
    assert await b.get("k") == "v"
    await b.delete("k")
    assert await b.get("k") is None


async def test_a_broken_redis_never_breaks_a_request():
    b = RedisBackend(FakeRedis(broken=True))
    assert await b.get("k") is None
    await b.set("k", "v", 10)
    await b.delete("k")


def test_redis_url_builds_a_client_when_the_library_is_there():
    pytest.importorskip("redis")
    assert isinstance(RedisBackend.from_url("redis://localhost:6399/0"), RedisBackend)
