import json

import httpx
import pytest

from app.model.port import ModelUnavailable, Turn
from app.model.providers.gemini import GeminiModel


def event(*texts) -> str:
    return "data: " + json.dumps({"candidates": [{"content": {"role": "model", "parts": [{"text": t} for t in texts]}}]}) + "\r\n\r\n"


def model(handler, **kw):
    return GeminiModel(httpx.AsyncClient(transport=httpx.MockTransport(handler)), "gkey", "gemini-test", **kw)


async def collect(m, turns=None):
    return "".join([c async for c in m.stream("SYSTEM", turns or [Turn("user", "salut")], 50)])


async def test_gemini_request_and_streamed_answer():
    seen = {}

    def handler(request):
        seen.update(url=str(request.url), key=request.headers.get("x-goog-api-key"), body=json.loads(request.content))
        return httpx.Response(200, text=event("Bon", "jour") + event("!") + "data: {broken\n\ndata: {\"candidates\": []}\n\n")

    turns = [Turn("user", "a"), Turn("assistant", "b"), Turn("user", "c")]
    assert await collect(model(handler), turns) == "Bonjour!"
    assert seen["url"].endswith("/models/gemini-test:streamGenerateContent?alt=sse")
    assert "gkey" not in seen["url"] and seen["key"] == "gkey"  # the key travels in a header only
    assert seen["body"]["systemInstruction"] == {"parts": [{"text": "SYSTEM"}]}
    assert [c["role"] for c in seen["body"]["contents"]] == ["user", "model", "user"]
    assert seen["body"]["generationConfig"] == {"maxOutputTokens": 50}


async def test_gemini_25_flash_does_not_spend_the_answer_on_thinking_and_other_models_are_left_alone():
    bodies = []

    def handler(request):
        bodies.append(json.loads(request.content))
        return httpx.Response(200, text=event("ok"))

    flash = GeminiModel(httpx.AsyncClient(transport=httpx.MockTransport(handler)), "k", "gemini-2.5-flash")
    other = GeminiModel(httpx.AsyncClient(transport=httpx.MockTransport(handler)), "k", "gemini-2.0-flash")
    await collect(flash)
    await collect(other)

    assert bodies[0]["generationConfig"]["thinkingConfig"] == {"thinkingBudget": 0}
    assert "thinkingConfig" not in bodies[1]["generationConfig"]  # older models refuse the setting


async def test_gemini_failure_is_model_unavailable_after_one_retry():
    calls = []

    def down(request):
        calls.append(1)
        return httpx.Response(429)

    with pytest.raises(ModelUnavailable):
        await collect(model(down))
    assert len(calls) == 2


async def test_gemini_connection_error_is_model_unavailable():
    def boom(request):
        raise httpx.ConnectError("no route")

    with pytest.raises(ModelUnavailable):
        await collect(model(boom))
