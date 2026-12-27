"""In-process cache: right for one copy of the service (the default). Oldest entries leave first."""
import time
from collections import OrderedDict
from collections.abc import Callable


class MemoryBackend:
    def __init__(self, max_items: int = 2000, clock: Callable[[], float] = time.monotonic):
        self._items: OrderedDict[str, tuple[float, str]] = OrderedDict()
        self._max, self._clock = max_items, clock

    async def get(self, key: str) -> str | None:
        entry = self._items.get(key)
        if entry is None:
            return None
        if entry[0] <= self._clock():
            del self._items[key]
            return None
        return entry[1]

    async def set(self, key: str, value: str, ttl: float) -> None:
        self._items[key] = (self._clock() + ttl, value)
        self._items.move_to_end(key)
        while len(self._items) > self._max:
            self._items.popitem(last=False)

    async def delete(self, key: str) -> None:
        self._items.pop(key, None)
