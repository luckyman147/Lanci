"""The whole service wired to fakes: real app, real SQLite (in memory), real cache, fake neighbours."""
from dataclasses import dataclass
from datetime import datetime, timezone

import httpx

from app.config import Settings
from app.main import create_app
from app.store.sqlite import SqliteStore
from app.wiring import Container, build
from tests.support.fakes import FakePlatform, ScriptedModel
from tests.support.keys import BUSINESS_PERMS, Keys


class Clock:
    def __init__(self):
        self.now = datetime(2030, 1, 1, 10, 0, tzinfo=timezone.utc)

    def __call__(self) -> datetime:
        return self.now


@dataclass
class Kit:
    client: httpx.AsyncClient
    platform: FakePlatform
    keys: Keys
    container: Container
    clock: Clock
    model: ScriptedModel

    def student(self, **kw) -> dict:
        return {"Authorization": "Bearer " + self.keys.mint(**kw)}

    def business(self, **kw) -> dict:
        return {"Authorization": "Bearer " + self.keys.mint(roles=("BUSINESS",), perms=BUSINESS_PERMS, **kw)}

    async def conversation(self, headers: dict, purpose: str = "student_help") -> str:
        response = await self.client.post("/api/v1/ai/conversations", json={"purpose": purpose}, headers=headers)
        return response.json()["id"]


async def make_kit(**overrides) -> Kit:
    keys, clock, model = Keys(), Clock(), ScriptedModel()
    platform = FakePlatform(keys)
    settings = Settings(identity_base_url="http://identity.test", marketplace_base_url="http://market.test",
                        internal_token="secret", daily_limit=3, **overrides)
    container = await build(settings, http=httpx.AsyncClient(transport=httpx.MockTransport(platform.handler)),
                            model=model, store=await SqliteStore.open(":memory:"), clock=clock)
    # a crash is answered with a 500 problem (what a real client sees) instead of being re-raised into the test
    transport = httpx.ASGITransport(app=create_app(container), raise_app_exceptions=False)
    client = httpx.AsyncClient(transport=transport, base_url="http://ai.test", headers={"X-Response-Format": "raw"})
    return Kit(client, platform, keys, container, clock, model)
