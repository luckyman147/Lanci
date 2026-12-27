import json

import httpx
import pytest
from fastapi.testclient import TestClient

from app.config import get_settings
from app.discovery.consul import Registration
from app.main import create_app


class FakeConsul:
    def __init__(self, failures=0):
        self.calls, self.failures = [], failures

    def handler(self, request: httpx.Request) -> httpx.Response:
        self.calls.append((request.method, request.url.path, request.content))
        if self.failures > 0:
            self.failures -= 1
            return httpx.Response(500)
        return httpx.Response(200)


def make(consul: FakeConsul, **kw) -> Registration:
    http = httpx.AsyncClient(transport=httpx.MockTransport(consul.handler))
    return Registration(http, "http://consul.test:8500/", "ai-service", kw.pop("address", "10.1.2.4"), 8084, **kw)


async def test_registers_with_a_health_check_and_removes_itself():
    consul = FakeConsul()
    r = make(consul)
    assert await r.register() is True
    method, path, body = consul.calls[0]
    assert (method, path) == ("PUT", "/v1/agent/service/register")
    payload = json.loads(body)
    assert payload["ID"] == "ai-service-10.1.2.4-8084" and payload["Name"] == "ai-service"
    assert payload["Check"]["HTTP"] == "http://10.1.2.4:8084/healthz"
    await r.deregister()
    assert consul.calls[1][1] == "/v1/agent/service/deregister/ai-service-10.1.2.4-8084" and not r.registered
    await r.deregister()  # already gone: nothing more is sent
    assert len(consul.calls) == 2


async def test_keeps_trying_every_five_seconds_until_consul_answers():
    consul, waits = FakeConsul(failures=2), []

    async def sleep(seconds):
        waits.append(seconds)

    r = make(consul, sleep=sleep)
    await r.run()
    assert waits == [5, 5] and r.registered and len(consul.calls) == 3


async def test_an_unreachable_consul_is_not_an_error():
    def boom(request):
        raise httpx.ConnectError("no route")

    r = Registration(httpx.AsyncClient(transport=httpx.MockTransport(boom)), "http://x", "ai-service", "", 8084)
    assert r.address  # found from the host name when not given
    assert await r.register() is False
    await r.deregister()


def test_starting_with_a_consul_that_is_down_still_works(monkeypatch, tmp_path):
    monkeypatch.setenv("AI_DB_PATH", str(tmp_path / "ai.sqlite3"))
    monkeypatch.setenv("AI_CONSUL_URL", "http://127.0.0.1:9")
    monkeypatch.setenv("AI_SERVICE_ADDRESS", "10.9.9.9")
    get_settings.cache_clear()
    try:
        with TestClient(create_app()) as client:
            assert client.get("/healthz").json()["status"] == "ok"
    finally:
        get_settings.cache_clear()
