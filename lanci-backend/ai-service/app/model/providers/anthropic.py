"""Adapter for the Anthropic Messages API (streamed). Tested against a fake server only."""
from collections.abc import AsyncIterator

import httpx

from app.core.breaker import Breaker
from app.model.port import Turn
from app.model.providers.sse import stream_events

URL = "https://api.anthropic.com/v1/messages"


def _text(event: dict) -> str:
    return event["delta"]["text"] if event.get("type") == "content_block_delta" else ""


class AnthropicModel:
    def __init__(self, http: httpx.AsyncClient, api_key: str, model: str, breaker: Breaker | None = None,
                 timeout: float = 20.0, url: str = URL):
        self._http, self._key, self.name = http, api_key, model
        self._breaker, self._timeout, self._url = breaker or Breaker(), timeout, url

    def stream(self, system: str, turns: list[Turn], max_tokens: int) -> AsyncIterator[str]:
        body = {"model": self.name, "max_tokens": max_tokens, "stream": True, "system": system,
                "messages": [{"role": t.role, "content": t.content} for t in turns]}
        headers = {"x-api-key": self._key, "anthropic-version": "2023-06-01"}
        return stream_events(self._http, self._breaker, self._url, headers, body, self._timeout, _text)
