"""The other services, as ai-service sees them: timeouts, a circuit breaker, and what gets cached."""
import uuid

import httpx
import pytest

from app.cache.memory import MemoryBackend
from app.cache.port import Cached
from app.clients.http import Upstream
from app.clients.identity import IdentityClient
from app.clients.marketplace import MarketplaceClient
from app.core.breaker import Breaker
from app.core.errors import UpstreamUnavailable
from tests.support.fakes import FakePlatform
from tests.support.keys import Keys


def wire(platform, **kw):
    http = httpx.AsyncClient(transport=httpx.MockTransport(platform.handler))
    cache = Cached(MemoryBackend())
    up = Upstream(http, "x", "http://x.test/", breaker=kw.get("breaker"))
    return up, cache


async def test_upstream_maps_answers():
    p = FakePlatform(Keys())
    up, _ = wire(p)
    assert (await up.get_json("/.well-known/jwks.json"))["keys"]
    assert await up.get_json("/api/v1/internal/students/x/status") is None  # 401: no body for us
    p.identity_down = True
    with pytest.raises(UpstreamUnavailable):
        await up.get_json("/.well-known/jwks.json")


async def test_upstream_network_error_and_open_circuit():
    def boom(request):
        raise httpx.ConnectTimeout("slow")

    breaker = Breaker(failures=2, reset_after=999)
    up = Upstream(httpx.AsyncClient(transport=httpx.MockTransport(boom)), "x", "http://x.test", breaker=breaker)
    for _ in range(3):
        with pytest.raises(UpstreamUnavailable):
            await up.get_json("/a")
    assert breaker.is_open


async def test_identity_profile_is_cached_and_keeps_no_name():
    p = FakePlatform(Keys())
    up, cache = wire(p)
    client, sid = IdentityClient(up, cache, "secret", 60), uuid.uuid4()
    assert await client.profile(sid) == {"school": "ESPRIT", "fieldOfStudy": "Design"}
    assert await client.profile(sid) == {"school": "ESPRIT", "fieldOfStudy": "Design"}
    assert p.calls["standing"] == 1
    assert "fullName" not in str(await cache.backend.get("lanci:ai:standing:" + str(sid)))


async def test_identity_profile_is_none_when_not_verified_wrong_secret_or_down():
    p = FakePlatform(Keys())
    up, cache = wire(p)
    p.standing = {"verified": False, "status": "PENDING"}
    assert await IdentityClient(up, cache, "secret", 60).profile(uuid.uuid4()) is None
    assert await IdentityClient(up, cache, "wrong", 60).profile(uuid.uuid4()) is None
    p.identity_down = True
    assert await IdentityClient(up, cache, "secret", 60).profile(uuid.uuid4()) is None


async def test_marketplace_opportunity_cache_and_hiding_of_non_live_ones():
    p = FakePlatform(Keys())
    up, cache = wire(p)
    client = MarketplaceClient(up, cache, 60, 300)
    oid = uuid.UUID(p.opportunity["id"])
    first = await client.opportunity(oid, "tok")
    assert first["title"] == "Logo pour un café" and "applicants" not in first and "myApplication" not in first
    await client.opportunity(oid, "tok")
    assert p.calls["opportunity"] == 1
    assert await client.opportunity(uuid.uuid4(), "tok") is None
    p.market_down = True
    with pytest.raises(UpstreamUnavailable):
        await client.opportunity(uuid.uuid4(), "tok")


async def test_marketplace_budgets_skip_jobs_without_a_budget():
    p = FakePlatform(Keys())
    p.items = [{"budgetMin": None, "budgetMax": None}, {"budgetMin": 100, "budgetMax": None},
               {"budgetMin": None, "budgetMax": 400}]
    up, cache = wire(p)
    assert await MarketplaceClient(up, cache, 60, 300).budgets(None, None) == [[100, 100], [400, 400]]
