"""One way to call another LANCI service: short timeout, circuit breaker, no raw errors leaking out."""
import httpx

from app.core.breaker import Breaker
from app.core.errors import UpstreamUnavailable


class Upstream:
    def __init__(self, http: httpx.AsyncClient, name: str, base_url: str, timeout: float = 0.5,
                 breaker: Breaker | None = None):
        self._http, self.name, self._base = http, name, base_url.rstrip("/")
        self._timeout, self._breaker = timeout, breaker or Breaker()

    async def get_json(self, path: str, *, headers: dict | None = None, params: dict | None = None):
        """The JSON body, or None when the other service says it does not exist (or refuses us).
        Raises UpstreamUnavailable when it cannot answer: timeout, network error, 5xx, open circuit."""
        if not self._breaker.allow():
            raise UpstreamUnavailable(self.name)
        try:
            response = await self._http.get(self._base + path, headers={"X-Response-Format": "raw", **(headers or {})}, params=params,
                                            timeout=self._timeout)
        except httpx.HTTPError as error:
            self._breaker.failure()
            raise UpstreamUnavailable(self.name) from error
        if response.status_code >= 500:
            self._breaker.failure()
            raise UpstreamUnavailable(self.name)
        self._breaker.success()
        return response.json() if response.status_code == 200 else None
