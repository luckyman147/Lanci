"""Stand-ins for the services around ai-service: one fake that answers like identity-service and
marketplace-service, and a model that says exactly what a test tells it to."""
from collections import Counter

import httpx

from app.model.port import ModelUnavailable

OPPORTUNITY = {"id": "11111111-1111-1111-1111-111111111111", "title": "Logo pour un café", "status": "ACTIVE",
               "description": "Un logo simple.", "type": "LOGO", "mode": "REMOTE", "city": "Tunis",
               "budgetMin": 100, "budgetMax": 200, "deadline": "2030-01-01", "companyName": "Café El Medina",
               "companySector": "Food", "applicants": 4, "myApplication": "SENT"}


class FakePlatform:
    """Counts the calls it gets, so tests can prove what was cached."""

    def __init__(self, keys):
        self.keys, self.calls = keys, Counter()
        self.identity_down = self.market_down = False
        self.settings: dict = {}  # what the back office chose, as identity answers on its internal endpoint
        self.standing = {"verified": True, "fullName": "Dev Student", "school": "ESPRIT", "fieldOfStudy": "Design"}
        self.opportunity = dict(OPPORTUNITY)
        self.items = [{"budgetMin": b, "budgetMax": b + 100} for b in (100, 150, 200, 250)]

    def handler(self, request: httpx.Request) -> httpx.Response:
        path = request.url.path
        if path == "/.well-known/jwks.json" or path.startswith("/api/v1/internal/"):
            return self._identity(request, path)
        if self.market_down:
            return httpx.Response(503)
        if path == "/api/v1/opportunities":
            self.calls["budgets"] += 1
            self.last_query = dict(request.url.params)
            return httpx.Response(200, json={"items": self.items})
        self.calls["opportunity"] += 1
        self.last_authorization = request.headers.get("authorization")
        known = path.endswith(self.opportunity["id"])
        return httpx.Response(200, json=self.opportunity) if known else httpx.Response(404)

    def _identity(self, request: httpx.Request, path: str) -> httpx.Response:
        if self.identity_down:
            return httpx.Response(503)
        if path == "/.well-known/jwks.json":
            self.calls["jwks"] += 1
            return httpx.Response(200, json=self.keys.jwks())
        if path == "/api/v1/internal/settings":
            self.calls["settings"] += 1
            return httpx.Response(200, json=self.settings)
        self.calls["standing"] += 1
        if request.headers.get("x-internal-token") != "secret":
            return httpx.Response(401)
        return httpx.Response(200, json=self.standing)


class ScriptedModel:
    """Yields the given chunks. `fail_at` raises ModelUnavailable before that chunk index (0 = before any)."""
    name = "scripted"

    def __init__(self, chunks=("Bonjour. ", "Voici un brouillon pour vous.")):
        self.chunks, self.fail_at, self.calls, self.last_system, self.last_turns = list(chunks), None, 0, "", []

    async def stream(self, system, turns, max_tokens):
        self.calls += 1
        self.last_system, self.last_turns = system, turns
        for i, chunk in enumerate(self.chunks):
            if self.fail_at == i:
                raise ModelUnavailable("down")
            yield chunk
