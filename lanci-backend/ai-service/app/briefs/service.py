"""A business writes one sentence, gets a brief it can post and a fair budget range (story AI-02).
The generated brief is cached: the same idea, kind, city, language, market range, prompt version and model
give the same answer for an hour without calling the provider again. A cached answer still counts toward
the daily limit (the limit is about messages sent, not about cost)."""
import hashlib
import json
import re
from collections.abc import Callable
from datetime import datetime

from app.briefs.budget import suggest_range
from app.cache.port import Cached
from app.chat.context import load_prompt
from app.chat.service import MODEL_DOWN, Rules, refuse, today
from app.clients.marketplace import MarketplaceClient
from app.core.errors import ApiError
from app.guards.input_guard import Refused, check_input
from app.guards.output_guard import SentenceGuard, detect_language, notice
from app.model.port import ChatModelPort, ModelUnavailable, Turn
from app.security.principal import Principal
from app.store.port import Store

PROMPT = "brief-generate.v1"
FORMAT = re.compile(r"TITLE:\s*(.+?)\s*\n+\s*DESCRIPTION:\s*(.+)", re.S)


def parse_brief(text: str) -> dict:
    found = FORMAT.search(text)
    if found:
        return {"title": found.group(1).strip()[:120], "description": found.group(2).strip()}
    first, _, rest = text.strip().partition("\n")
    return {"title": first[:120], "description": rest.strip() or first}


class BriefService:
    def __init__(self, store: Store, model: ChatModelPort, market: MarketplaceClient, cache: Cached, rules: Rules,
                 ttl: float, clock: Callable[[], datetime]):
        self.store, self.model, self.market, self.cache = store, model, market, cache
        self.rules, self.ttl, self.clock = rules, ttl, clock

    async def _write(self, idea: str, budget: dict | None) -> dict:
        system = load_prompt(PROMPT)
        if budget:
            system += f"\nMarket budget for similar jobs: {budget['min']} to {budget['max']} TND."
        guard, parts = SentenceGuard(self.rules.max_answer_chars), []
        async for chunk in self.model.stream(system, [Turn("user", idea)], self.rules.max_tokens):
            parts.append(guard.feed(chunk))
        parts.append(guard.flush())
        return parse_brief("".join(parts))

    async def create(self, who: Principal, idea: str, kind: str | None, city: str | None) -> dict:
        who.require("ai:brief:use")
        try:
            text = check_input(idea)
        except Refused as refused:
            raise refuse(refused.reason) from refused
        budget = suggest_range(await self.market.budgets(kind, city))
        language = detect_language(text)
        day = today(self.clock)
        limit = await self.rules.daily()
        used = await self.store.take_quota(who.user_id, day, limit)
        if used is None:
            raise ApiError(429, "DAILY_LIMIT_REACHED", "You reached today's limit of messages.",
                           limit=limit)
        fresh = []

        async def generate() -> dict:
            fresh.append(True)
            return await self._write(text, budget)

        key = hashlib.sha256(json.dumps([" ".join(text.lower().split()), kind, (city or "").strip().lower(), budget,
                                         language, PROMPT, self.model.name]).encode()).hexdigest()
        try:
            brief = await self.cache.json(f"brief:{key}", self.ttl, generate)
        except ModelUnavailable as error:
            await self.store.refund_quota(who.user_id, day)
            raise ApiError(503, "MODEL_UNAVAILABLE", MODEL_DOWN) from error
        return {**brief, "budget": budget, "cached": not fresh, "promptVersion": PROMPT, "notice": notice(language),
                "remaining": limit - used}
