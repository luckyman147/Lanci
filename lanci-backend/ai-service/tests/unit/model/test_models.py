import json

import httpx
import pytest

from app.core.breaker import Breaker
from app.model.providers.anthropic import AnthropicModel
from app.model.port import ModelUnavailable, Turn
from app.model.stub import StubModel


async def collect(model, system="s", text="hello"):
    return "".join([c async for c in model.stream(system, [Turn("user", text)], 100)])


async def test_stub_answers_in_the_language_of_the_question():
    m = StubModel()
    assert "Bonjour" in await collect(m, text="Je cherche un logo pour mon café")
    assert "Hello" in await collect(m, text="I need a logo")
    assert "مرحبا" in await collect(m, text="أحتاج شعارا لمقهاي")
    assert "TITLE:" in await collect(m, system="... TITLE: ...", text="un site")
    assert m.calls == 4 and await collect(StubModel(delay=0.001)) != ""


def sse(*texts) -> str:
    lines = ["event: message_start", 'data: {"type": "message_start"}', ""]
    for t in texts:
        lines += ["event: content_block_delta", "data: " + json.dumps({"type": "content_block_delta",
                                                                      "delta": {"type": "text_delta", "text": t}}), ""]
    return "\n".join(lines + ["data: not json", "data: [DONE]", ""])


def model(handler, **kw):
    return AnthropicModel(httpx.AsyncClient(transport=httpx.MockTransport(handler)), "key", "claude-test", **kw)


async def test_anthropic_streams_text_and_sends_the_right_request():
    seen = {}

    def handler(request):
        seen["headers"], seen["body"] = request.headers, json.loads(request.content)
        return httpx.Response(200, text=sse("Bon", "jour"))

    assert await collect(model(handler), "SYSTEM", "salut") == "Bonjour"
    assert seen["headers"]["x-api-key"] == "key" and seen["headers"]["anthropic-version"] == "2023-06-01"
    assert seen["body"] == {"model": "claude-test", "max_tokens": 100, "stream": True, "system": "SYSTEM",
                            "messages": [{"role": "user", "content": "salut"}]}


async def test_one_retry_before_the_first_word_then_a_clear_failure():
    attempts = []

    def flaky(request):
        attempts.append(1)
        return httpx.Response(503) if len(attempts) == 1 else httpx.Response(200, text=sse("ok"))

    assert await collect(model(flaky)) == "ok" and len(attempts) == 2
    attempts.clear()
    with pytest.raises(ModelUnavailable):
        await collect(model(lambda r: httpx.Response(500)))


async def test_circuit_opens_after_repeated_failures():
    calls = []

    def down(request):
        calls.append(1)
        return httpx.Response(500)

    m = model(down, breaker=Breaker(failures=1, reset_after=999))  # a failed call = two tries = one failure
    with pytest.raises(ModelUnavailable):
        await collect(m)
    n = len(calls)
    with pytest.raises(ModelUnavailable):
        await collect(m)  # circuit is open: the provider is not called
    assert len(calls) == n
