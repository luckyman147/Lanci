"""What the assistant asks marketplace-service: one opportunity (for outreach help) and the budgets of
similar opportunities (for a fair price range). Both are cached; when marketplace is down the assistant
still works, just without that context."""
from uuid import UUID

from app.cache.port import Cached
from app.clients.http import Upstream
from app.core.errors import UpstreamUnavailable

KEEP = ("title", "description", "type", "mode", "city", "budgetMin", "budgetMax", "deadline", "companyName",
        "companySector")


class MarketplaceClient:
    def __init__(self, upstream: Upstream, cache: Cached, opportunity_ttl: float, budget_ttl: float):
        self._up, self._cache = upstream, cache
        self._opportunity_ttl, self._budget_ttl = opportunity_ttl, budget_ttl

    async def opportunity(self, opportunity_id: UUID, bearer: str) -> dict | None:
        """Public facts of one opportunity, read with the caller's own token. None if not visible to them.
        Marketplace-down raises UpstreamUnavailable: the caller decides what to do."""
        async def load():
            body = await self._up.get_json(f"/api/v1/opportunities/{opportunity_id}",
                                           headers={"Authorization": f"Bearer {bearer}"})
            # only live opportunities: a paused or closed one is visible to its owner alone, so it is never
            # kept in a cache that other users read from
            return {k: body.get(k) for k in KEEP} if body and body.get("status") == "ACTIVE" else None

        return await self._cache.json(f"opportunity:{opportunity_id}", self._opportunity_ttl, load)

    async def budgets(self, kind: str | None, city: str | None) -> list[list[int]]:
        """[[min, max], ...] of the current opportunities of that kind and city that state a budget."""
        async def load():
            params = {k: v for k, v in {"type": kind, "city": city, "size": 50}.items() if v}
            body = await self._up.get_json("/api/v1/opportunities", params=params)
            items = (body or {}).get("items", [])
            return [[o["budgetMin"] or o["budgetMax"], o["budgetMax"] or o["budgetMin"]]
                    for o in items if o.get("budgetMin") or o.get("budgetMax")]

        try:
            return await self._cache.json(f"budgets:{kind}:{(city or '').lower()}", self._budget_ttl, load) or []
        except UpstreamUnavailable:
            return []
