"""What the assistant asks identity-service: "is this student verified, and what do they study?"
Only school and field of study are kept (no name: the model never needs it). Cached for a short time."""
from uuid import UUID

from app.cache.port import Cached
from app.clients.http import Upstream
from app.core.errors import UpstreamUnavailable


class IdentityClient:
    def __init__(self, upstream: Upstream, cache: Cached, internal_token: str, ttl: float):
        self._up, self._cache, self._token, self._ttl = upstream, cache, internal_token, ttl

    async def profile(self, student_id: UUID) -> dict | None:
        """{"school", "fieldOfStudy"} of a verified student; None when not verified or identity cannot answer."""
        async def load():
            body = await self._up.get_json(f"/api/v1/internal/students/{student_id}/status",
                                           headers={"X-Internal-Token": self._token})
            if not body or not body.get("verified"):
                return None
            return {"school": body.get("school"), "fieldOfStudy": body.get("fieldOfStudy")}

        try:
            return await self._cache.json(f"standing:{student_id}", self._ttl, load)
        except UpstreamUnavailable:
            return None
