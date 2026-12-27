"""Adapter for Google Gemini (Generative Language API, streamGenerateContent over server-sent events).
The key goes in a header, never in the URL, so it cannot end up in a log. Tested against a fake server only."""
from collections.abc import AsyncIterator

import httpx

from app.core.breaker import Breaker
from app.model.port import Turn
from app.model.providers.sse import stream_events

BASE = "https://generativelanguage.googleapis.com/v1beta/models"


def _text(event: dict) -> str:
    parts = event["candidates"][0]["content"]["parts"]
    return "".join(p.get("text", "") for p in parts)


class GeminiModel:
    def __init__(self, http: httpx.AsyncClient, api_key: str, model: str, breaker: Breaker | None = None,
                 timeout: float = 20.0, base: str = BASE):
        self._http, self._key, self.name = http, api_key, model
        self._breaker, self._timeout, self._base = breaker or Breaker(), timeout, base

    def stream(self, system: str, turns: list[Turn], max_tokens: int) -> AsyncIterator[str]:
        body = {"systemInstruction": {"parts": [{"text": system}]},
                "contents": [{"role": "model" if t.role == "assistant" else "user", "parts": [{"text": t.content}]}
                             for t in turns],
                "generationConfig": {"maxOutputTokens": max_tokens}}
        if "2.5-flash" in self.name:
            # Gemini 2.5 Flash "thinks" before it answers and the thinking counts against maxOutputTokens: with the
            # short answers of this service it could use them all and send back nothing. Short answers need no thinking.
            body["generationConfig"]["thinkingConfig"] = {"thinkingBudget": 0}
        url = f"{self._base}/{self.name}:streamGenerateContent?alt=sse"
        return stream_events(self._http, self._breaker, url, {"x-goog-api-key": self._key}, body, self._timeout, _text)
