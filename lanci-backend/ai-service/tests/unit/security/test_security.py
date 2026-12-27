"""Token checking against identity's published keys: cached, follows rotations, survives an identity outage."""
import httpx
import pytest

from app.cache.memory import MemoryBackend
from app.cache.port import Cached
from app.clients.http import Upstream
from app.core.errors import ApiError
from app.security.jwks import KeyStore
from app.security.principal import Authenticator
from tests.support.fakes import FakePlatform
from tests.support.keys import AUDIENCE, ISSUER, Keys


def setup(platform, clock=None):
    http = httpx.AsyncClient(transport=httpx.MockTransport(platform.handler))
    store = KeyStore(Upstream(http, "identity", "http://identity.test"), Cached(MemoryBackend()), 600,
                     **({"clock": clock} if clock else {}))
    return store, Authenticator(store, ISSUER, AUDIENCE)


async def test_keys_are_fetched_once_for_many_tokens():
    p = FakePlatform(Keys())
    _, auth = setup(p)
    for _ in range(5):
        principal = await auth.authenticate("Bearer " + p.keys.mint(roles=("STUDENT",)))
    assert p.calls["jwks"] == 1 and principal.is_student and "ai:chat:use" in principal.perms
    principal.require("ai:chat:use")
    with pytest.raises(ApiError) as e:
        principal.require("user:suspend")
    assert e.value.status == 403


async def test_wrong_issuer_audience_and_missing_claims_are_refused():
    p = FakePlatform(Keys())
    _, auth = setup(p)
    for claims in [{"iss": "https://evil"}, {"aud": "other"}, {"sub": "not-a-uuid"}]:
        with pytest.raises(ApiError):
            await auth.authenticate("Bearer " + p.keys.mint(**claims))
    with pytest.raises(ApiError):
        await auth.authenticate(None)


async def test_a_rotated_key_is_picked_up_but_at_most_every_30_seconds():
    old = Keys(kid="old")
    p = FakePlatform(old)
    now = [1000.0]
    store, auth = setup(p, clock=lambda: now[0])
    await auth.authenticate("Bearer " + old.mint())
    p.keys = new = Keys(kid="new")
    assert (await auth.authenticate("Bearer " + new.mint())).perms  # unknown kid: fetched again
    calls = p.calls["jwks"]
    for _ in range(5):
        with pytest.raises(ApiError):
            await auth.authenticate("Bearer " + Keys(kid="ghost").mint())
    assert p.calls["jwks"] <= calls + 1  # a flood of unknown key ids cannot flood identity
    assert await store.key(None) is None


async def test_keys_already_known_still_work_when_identity_is_down():
    p = FakePlatform(Keys())
    store, auth = setup(p)
    await auth.authenticate("Bearer " + p.keys.mint())
    p.identity_down = True
    await store._cache.forget("jwks")
    assert (await auth.authenticate("Bearer " + p.keys.mint())).user_id
    with pytest.raises(ApiError):  # but a key never seen cannot be invented
        await auth.authenticate("Bearer " + Keys(kid="never").mint())
