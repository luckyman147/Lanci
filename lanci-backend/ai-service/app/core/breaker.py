"""A small circuit breaker: after N failures in a row it refuses calls for a while, then lets one through."""
import time
from collections.abc import Callable


class Breaker:
    def __init__(self, failures: int = 5, reset_after: float = 30.0, clock: Callable[[], float] = time.monotonic):
        self._limit, self._reset, self._clock = failures, reset_after, clock
        self._count = 0
        self._opened_at: float | None = None

    def allow(self) -> bool:
        if self._opened_at is None:
            return True
        if self._clock() - self._opened_at >= self._reset:
            self._opened_at = self._clock()  # one trial call; others wait for its result
            return True
        return False

    def success(self) -> None:
        self._count, self._opened_at = 0, None

    def failure(self) -> None:
        self._count += 1
        if self._count >= self._limit:
            self._opened_at = self._clock()

    @property
    def is_open(self) -> bool:
        return self._opened_at is not None
