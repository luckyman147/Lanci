"""The only door to a model provider (architecture v1.3, ADR-007). Everything else in the service talks to
`ChatModelPort`; changing provider means writing one more adapter, nothing else."""
from collections.abc import AsyncIterator
from dataclasses import dataclass
from typing import Protocol


class ModelUnavailable(Exception):
    """The provider is down, too slow or refused. The rest of LANCI is not affected."""


@dataclass(frozen=True)
class Turn:
    role: str  # "user" or "assistant"
    content: str


class ChatModelPort(Protocol):
    name: str

    def stream(self, system: str, turns: list[Turn], max_tokens: int) -> AsyncIterator[str]: ...
