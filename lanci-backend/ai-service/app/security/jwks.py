"""The public keys identity-service signs tokens with. Cached; a token with an unknown key id makes us
fetch again (a key rotation), at most once every 30 seconds; if identity is down the last keys we saw keep
working, so the assistant does not stop at the same moment as sign-in."""
import time
from collections.abc import Callable

import jwt

from app.cache.port import Cached
from app.clients.http import Upstream
from app.core.errors import UpstreamUnavailable


class KeyStore:
    def __init__(self, upstream: Upstream, cache: Cached, ttl: float, clock: Callable[[], float] = time.monotonic):
        self._up, self._cache, self._ttl, self._clock = upstream, cache, ttl, clock
        self._last_good: dict[str, dict] = {}
        self._last_forced = -1e9

    async def _fetch(self) -> dict[str, dict]:
        async def load():
            body = await self._up.get_json("/.well-known/jwks.json")
            return {k["kid"]: k for k in (body or {}).get("keys", []) if "kid" in k} or None

        keys = await self._cache.json("jwks", self._ttl, load)
        if keys:
            self._last_good = keys
        return keys or {}

    async def key(self, kid: str | None):
        """The public key for this key id, or None when no such key exists."""
        try:
            keys = await self._fetch()
            if kid not in keys and self._clock() - self._last_forced >= 30:
                self._last_forced = self._clock()
                await self._cache.forget("jwks")
                keys = await self._fetch()
        except UpstreamUnavailable:
            keys = self._last_good
        jwk = keys.get(kid) if kid else None
        return jwt.PyJWK(jwk).key if jwk else None
