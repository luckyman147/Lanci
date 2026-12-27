"""What every streaming provider shares: a POST that answers with server-sent events, a timeout, one retry
before the first word, and the circuit breaker. A provider only says how to build the request and how to
read one event."""
import json
from collections.abc import AsyncIterator, Callable

import httpx

from app.core.breaker import Breaker
from app.model.port import ModelUnavailable


async def stream_events(http: httpx.AsyncClient, breaker: Breaker, url: str, headers: dict, body: dict,
                        timeout: float, text_of: Callable[[dict], str]) -> AsyncIterator[str]:
    if not breaker.allow():
        raise ModelUnavailable("circuit open")
    for attempt in (1, 2):
        started = False
        try:
            async with http.stream("POST", url, json=body, headers=headers, timeout=timeout) as response:
                if response.status_code >= 400:
                    raise httpx.HTTPStatusError("provider refused", request=response.request, response=response)
                async for line in response.aiter_lines():
                    if text := _read(line, text_of):
                        started = True
                        yield text
            breaker.success()
            return
        except httpx.HTTPError as error:
            if started or attempt == 2:
                breaker.failure()
                raise ModelUnavailable(type(error).__name__) from error


def _read(line: str, text_of: Callable[[dict], str]) -> str:
    if not line.startswith("data:"):
        return ""
    try:
        return text_of(json.loads(line[5:]))
    except (json.JSONDecodeError, AttributeError, KeyError, IndexError, TypeError):
        return ""
