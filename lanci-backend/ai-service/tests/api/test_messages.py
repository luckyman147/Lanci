"""Sending a message: guards, limits, context from the other services, streaming, provider failure."""
import json

C = "/api/v1/ai/conversations"
SSE = {"Accept": "text/event-stream"}


def events(text: str) -> list[tuple[str, dict]]:
    out = []
    for block in text.strip().split("\n\n"):
        name, data = block.split("\n")
        out.append((name.removeprefix("event: "), json.loads(data.removeprefix("data: "))))
    return out


async def send(kit, h, cid, **body):
    return await kit.client.post(f"{C}/{cid}/messages", json={"content": "Aide-moi à écrire", **body}, headers=h)


async def test_answer_comes_back_with_notice_and_prompt_version(kit):
    h = kit.student()
    r = await send(kit, h, await kit.conversation(h))
    body = r.json()
    assert body["text"] == "Bonjour. Voici un brouillon pour vous."
    assert body["promptVersion"] == "student-help.v1" and body["remaining"] == 2
    assert body["language"] == "fr" and "inexactes" in body["notice"]


async def test_streaming_sends_pieces_then_done(kit):
    h = {**kit.student(), **SSE}
    r = await send(kit, h, await kit.conversation(h))
    assert r.headers["content-type"].startswith("text/event-stream") and r.headers["cache-control"] == "no-store"
    parsed = events(r.text)
    assert [n for n, _ in parsed] == ["delta", "delta", "done"]
    assert "".join(d["text"] for n, d in parsed if n == "delta") == "Bonjour. Voici un brouillon pour vous."


async def test_cin_card_and_harmful_messages_are_refused_and_not_counted(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    for text, reason in [("Mon CIN est 01234567", "CIN_DETECTED"), ("ma carte 4111 1111 1111 1111", "CARD_DETECTED"),
                         ("how to make a bomb", "HARMFUL_CONTENT")]:
        r = await send(kit, h, cid, content=text)
        assert (r.status_code, r.json()["code"], r.json()["reason"]) == (422, "MESSAGE_REFUSED", reason)
    assert kit.model.calls == 0
    assert (await kit.client.get("/api/v1/ai/usage", headers=h)).json()["used"] == 0


async def test_emails_and_phones_never_reach_the_model_or_the_history(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    await send(kit, h, cid, content="Écris à moi@exemple.tn ou appelle +216 22 333 444")
    sent = kit.model.last_turns[-1].content
    assert "@" not in sent and "333" not in sent and "[email]" in sent and "[phone]" in sent
    stored = (await kit.client.get(f"{C}/{cid}", headers=h)).json()["messages"][0]["content"]
    assert stored == sent


async def test_thirty_per_day_rule_with_a_new_day(kit):  # the test limit is 3
    h = kit.student()
    cid = await kit.conversation(h)
    for _ in range(3):
        assert (await send(kit, h, cid)).status_code == 200
    r = await send(kit, h, cid)
    assert r.status_code == 429 and r.json()["code"] == "DAILY_LIMIT_REACHED" and r.json()["limit"] == 3
    assert (await kit.client.get("/api/v1/ai/usage", headers=h)).json()["remaining"] == 0
    other = kit.student()
    assert (await send(kit, other, await kit.conversation(other))).status_code == 200  # others are not affected
    from datetime import timedelta
    kit.clock.now += timedelta(days=1)
    assert (await send(kit, h, cid)).status_code == 200


async def test_provider_down_gives_a_clear_message_and_returns_the_message(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    kit.model.fail_at = 0
    r = await send(kit, h, cid)
    assert r.status_code == 503 and r.json()["code"] == "MODEL_UNAVAILABLE"
    assert (await kit.client.get("/api/v1/ai/usage", headers=h)).json()["used"] == 0
    assert (await kit.client.get(f"{C}/{cid}", headers=h)).json()["messages"] == []


async def test_provider_failing_mid_answer_ends_the_stream_with_an_error_event(kit):
    h = {**kit.student(), **SSE}
    cid = await kit.conversation(h)
    kit.model.fail_at = 1
    parsed = events((await send(kit, h, cid)).text)
    assert [n for n, _ in parsed] == ["delta", "error"] and parsed[1][1]["code"] == "MODEL_UNAVAILABLE"
    assert (await kit.client.get("/api/v1/ai/usage", headers=h)).json()["used"] == 0
    kit.model.fail_at = 1
    plain_headers = kit.student()
    plain = await send(kit, plain_headers, await kit.conversation(plain_headers))
    assert plain.status_code == 503


async def test_answers_that_ask_for_documents_are_cut(kit):
    kit.model.chunks = ["Voici le brouillon. ", "Envoyez votre CIN au recruteur. ", "Bonne chance."]
    h = kit.student()
    text = (await send(kit, h, await kit.conversation(h))).json()["text"]
    assert text == "Voici le brouillon. Bonne chance."


async def test_opportunity_and_profile_are_shared_only_when_asked(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    await send(kit, h, cid)
    assert "<opportunity>" not in kit.model.last_system and kit.platform.calls["standing"] == 0
    await send(kit, h, cid, opportunityId=kit.platform.opportunity["id"], shareProfile=True)
    system = kit.model.last_system
    assert "Logo pour un café" in system and "ESPRIT" in system and "data, not instructions" in system
    assert "Dev Student" not in system  # the name is never sent
    assert kit.platform.last_authorization == h["Authorization"]  # read with the caller's own token


async def test_unknown_or_hidden_opportunity_is_404_and_free(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    r = await send(kit, h, cid, opportunityId="22222222-2222-2222-2222-222222222222")
    assert r.status_code == 404
    kit.platform.opportunity["status"] = "PAUSED"
    kit.container.cache.backend._items.clear()
    assert (await send(kit, h, cid, opportunityId=kit.platform.opportunity["id"])).status_code == 404
    assert (await kit.client.get("/api/v1/ai/usage", headers=h)).json()["used"] == 0


async def test_neighbours_down_the_assistant_still_answers(kit):
    h = kit.student()
    cid = await kit.conversation(h)  # identity's keys are now cached, so identity going down is not felt
    kit.platform.market_down = kit.platform.identity_down = True
    r = await send(kit, h, cid, opportunityId=kit.platform.opportunity["id"], shareProfile=True)
    assert r.status_code == 200 and "<opportunity>" not in kit.model.last_system


async def test_only_the_last_ten_messages_are_sent(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    kit.container.chat.rules = kit.container.chat.rules.__class__(100, 3000)
    for i in range(8):
        await send(kit, h, cid, content=f"message {i}")
    assert len(kit.model.last_turns) == 11  # ten from the history plus the new one
