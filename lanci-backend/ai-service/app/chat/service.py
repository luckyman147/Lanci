"""One message, from the input guard to the stored answer (architecture v1.3, 9.1; stories AI-01, AI-03).
Order matters: nothing is counted or sent to the model before the guard and the context are done, and a
message is given back to the user's daily allowance when the provider fails."""
from collections.abc import AsyncIterator, Awaitable, Callable
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from uuid import UUID

from app.chat.context import PURPOSES, system_prompt, turns
from app.clients.identity import IdentityClient
from app.clients.marketplace import MarketplaceClient
from app.core.errors import ApiError, UpstreamUnavailable
from app.guards.input_guard import Refused, check_input
from app.guards.output_guard import SentenceGuard, detect_language, notice
from app.model.port import ChatModelPort, ModelUnavailable
from app.security.principal import Principal
from app.store.port import Store

TUNIS = timezone(timedelta(hours=1))  # Tunisia has no daylight saving time
MODEL_DOWN = "The assistant is not available right now. Try again in a few minutes."


@dataclass(frozen=True)
class Rules:
    daily_limit: int  # the value from the environment; used when staff settings are not available
    max_answer_chars: int
    max_tokens: int = 700
    limits: object | None = None  # anything with `async def daily_limit()`: the value staff chose in the back office

    async def daily(self) -> int:
        return await self.limits.daily_limit() if self.limits is not None else self.daily_limit


def today(clock: Callable[[], datetime]) -> date:
    return clock().astimezone(TUNIS).date()


def refuse(reason: str) -> ApiError:
    return ApiError(422, "MESSAGE_REFUSED", "This message cannot be sent.", reason=reason)


class Reply:
    """The guarded answer as it is produced, then `done()` stores it and returns what the screen shows."""

    def __init__(self, pieces: AsyncIterator[str], done: Callable[[], Awaitable[dict]]):
        self.pieces, self.done = pieces, done


class ChatService:
    def __init__(self, store: Store, model: ChatModelPort, market: MarketplaceClient, identity: IdentityClient,
                 rules: Rules, clock: Callable[[], datetime]):
        self.store, self.model, self.market, self.identity = store, model, market, identity
        self.rules, self.clock = rules, clock

    async def _opportunity(self, who: Principal, opportunity_id: UUID | None) -> dict | None:
        if opportunity_id is None:
            return None
        try:
            found = await self.market.opportunity(opportunity_id, who.token)
        except UpstreamUnavailable:
            return None  # the assistant still helps, without the details
        if found is None:
            raise ApiError(404, "NOT_FOUND", "Opportunity not found.")
        return found

    async def start(self, who: Principal, conversation_id: UUID, content: str, opportunity_id: UUID | None,
                    share_profile: bool) -> Reply:
        conv = await self.store.conversation(who.user_id, conversation_id)
        if conv is None:
            raise ApiError(404, "NOT_FOUND", "Conversation not found.")
        who.require(PURPOSES[conv.purpose][1])
        try:
            text = check_input(content)
        except Refused as refused:
            raise refuse(refused.reason) from refused
        opportunity = await self._opportunity(who, opportunity_id)
        profile = await self.identity.profile(who.user_id) if share_profile and who.is_student else None
        day = today(self.clock)
        limit = await self.rules.daily()
        used = await self.store.take_quota(who.user_id, day, limit)
        if used is None:
            raise ApiError(429, "DAILY_LIMIT_REACHED", "You reached today's limit of messages.",
                           limit=limit)
        system, version = system_prompt(conv.purpose, opportunity, profile)
        source = self.model.stream(system, turns(await self.store.messages(conv.id), text), self.rules.max_tokens)
        try:
            first = await anext(source, None)
        except ModelUnavailable as error:
            await self.store.refund_quota(who.user_id, day)
            raise ApiError(503, "MODEL_UNAVAILABLE", MODEL_DOWN) from error
        guard, kept = SentenceGuard(self.rules.max_answer_chars), []

        async def pieces() -> AsyncIterator[str]:
            try:
                chunks = [] if first is None else [first]
                async for chunk in _chain(chunks, source):
                    if out := guard.feed(chunk):
                        kept.append(out)
                        yield out
            except ModelUnavailable:
                await self.store.refund_quota(who.user_id, day)
                raise
            if tail := guard.flush():
                kept.append(tail)
                yield tail

        async def done() -> dict:
            answer = "".join(kept)
            await self.store.add_message(conv.id, "user", text, None, len(text) // 4)
            await self.store.add_message(conv.id, "assistant", answer, version, len(answer) // 4)
            language = detect_language(text)
            return {"promptVersion": version, "language": language, "notice": notice(language),
                    "remaining": limit - used}

        return Reply(pieces(), done)


async def _chain(first: list[str], rest: AsyncIterator[str]) -> AsyncIterator[str]:
    for chunk in first:
        yield chunk
    async for chunk in rest:
        yield chunk
