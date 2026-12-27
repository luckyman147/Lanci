import asyncio

import pytest

from app.cache.memory import MemoryBackend
from app.cache.port import Cached


class Calls:
    def __init__(self, value="v"):
        self.n, self.value = 0, value

    async def __call__(self):
        self.n += 1
        await asyncio.sleep(0.01)
        return self.value


async def test_second_read_is_a_hit_and_the_loader_runs_once():
    cache, load = Cached(MemoryBackend()), Calls({"a": [1, 2]})
    assert await cache.json("k", 60, load) == {"a": [1, 2]}
    assert await cache.json("k", 60, load) == {"a": [1, 2]}
    assert load.n == 1 and cache.stats() == {"hits": 1, "misses": 1}


async def test_many_requests_at_once_share_one_load():
    cache, load = Cached(MemoryBackend()), Calls()
    assert await asyncio.gather(*[cache.json("k", 60, load) for _ in range(20)]) == ["v"] * 20
    assert load.n == 1


async def test_entries_expire_and_none_is_never_stored():
    now = [0.0]
    cache = Cached(MemoryBackend(clock=lambda: now[0]))
    load = Calls()
    await cache.json("k", 10, load)
    now[0] = 9.9
    await cache.json("k", 10, load)
    now[0] = 10.1
    await cache.json("k", 10, load)
    assert load.n == 2
    nothing = Calls(None)
    await cache.json("n", 10, nothing)
    await cache.json("n", 10, nothing)
    assert nothing.n == 2


async def test_errors_are_not_stored_and_reach_every_waiter():
    cache = Cached(MemoryBackend())

    async def boom():
        await asyncio.sleep(0.01)
        raise ValueError("down")

    results = await asyncio.gather(*[cache.json("k", 60, boom) for _ in range(3)], return_exceptions=True)
    assert all(isinstance(r, ValueError) for r in results)
    assert await cache.json("k", 60, Calls("ok")) == "ok"


async def test_forget_removes_an_entry():
    cache, load = Cached(MemoryBackend()), Calls()
    await cache.json("k", 60, load)
    await cache.forget("k")
    await cache.json("k", 60, load)
    assert load.n == 2


async def test_a_cancelled_waiter_does_not_cancel_the_shared_load():
    cache, load = Cached(MemoryBackend()), Calls()
    first = asyncio.create_task(cache.json("k", 60, load))
    await asyncio.sleep(0)
    waiter = asyncio.create_task(cache.json("k", 60, load))
    await asyncio.sleep(0)
    waiter.cancel()
    assert await first == "v"
    with pytest.raises(asyncio.CancelledError):
        await waiter
