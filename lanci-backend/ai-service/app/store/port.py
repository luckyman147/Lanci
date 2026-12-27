"""What the service remembers: conversations (kept 90 days, deletable by their owner) and the daily message
counter (a row per user per day, story AI-03). Every read and write is scoped to the owner's user id."""
from dataclasses import dataclass
from datetime import date, datetime
from typing import Protocol
from uuid import UUID


@dataclass(frozen=True)
class Conversation:
    id: UUID
    user_id: UUID
    purpose: str
    created_at: datetime


@dataclass(frozen=True)
class StoredMessage:
    id: UUID
    role: str
    content: str
    prompt_version: str | None
    created_at: datetime


class Store(Protocol):
    async def create_conversation(self, user_id: UUID, purpose: str) -> Conversation: ...

    async def conversation(self, user_id: UUID, conversation_id: UUID) -> Conversation | None: ...

    async def conversations(self, user_id: UUID) -> list[Conversation]: ...

    async def messages(self, conversation_id: UUID, last: int = 50) -> list[StoredMessage]: ...

    async def add_message(self, conversation_id: UUID, role: str, content: str, prompt_version: str | None,
                          tokens: int) -> StoredMessage: ...

    async def delete_conversation(self, user_id: UUID, conversation_id: UUID) -> bool: ...

    async def take_quota(self, user_id: UUID, day: date, limit: int) -> int | None:
        """Count one message for that day and return how many were used, or None when the limit is reached."""

    async def refund_quota(self, user_id: UUID, day: date) -> None: ...

    async def used(self, user_id: UUID, day: date) -> int: ...

    async def stats(self, today: date, daily_limit: int, days: int = 14) -> dict:
        """Counters only (no text, no user ids): what the AI monitor page of the back office shows."""

    async def purge_before(self, cutoff: datetime) -> int: ...

    async def close(self) -> None: ...
