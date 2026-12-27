"""The AI monitor of the back office: counters for staff who may read the activity log, never text or people,
and the daily limit that staff chose (AI-03 and AI-04)."""
STATS = "/api/v1/ai/admin/stats"
MESSAGES = "/api/v1/ai/conversations/{}/messages"


def staff(kit, perms=("audit:read",)):
    return {"Authorization": "Bearer " + kit.keys.mint(roles=("ADMIN",), perms=list(perms), mfa=True)}


async def test_only_staff_who_read_the_log_see_the_stats(kit):
    assert (await kit.client.get(STATS)).status_code == 401
    assert (await kit.client.get(STATS, headers=kit.student())).status_code == 403
    assert (await kit.client.get(STATS, headers=staff(kit, ("user:read",)))).status_code == 403
    assert (await kit.client.get(STATS, headers=staff(kit))).status_code == 200


async def test_the_numbers_follow_what_people_did_and_show_no_text(kit):
    mine = kit.student()
    c = await kit.conversation(mine)
    sent = await kit.client.post(MESSAGES.format(c), json={"content": "Aide-moi à écrire un message"}, headers=mine)
    assert sent.status_code == 200, sent.text

    body = (await kit.client.get(STATS, headers=staff(kit))).json()

    assert body["conversations"]["total"] == 1 and body["conversations"]["byPurpose"] == {"student_help": 1}
    assert body["messages"]["total"] == 2 and body["messages"]["estimatedTokens"] > 0
    assert len(body["messages"]["perDay"]) == 14
    assert body["today"]["activeUsers"] == 1 and body["today"]["messages"] == 1 and body["today"]["usersAtLimit"] == 0
    assert body["dailyLimit"] == 3 and body["provider"] == "stub"
    # the store dates messages with the real clock: ask for the real day to see the user message counted
    from datetime import date
    real = await kit.container.store.stats(date.today(), 3)
    assert real["messages"]["perDay"][-1] == {"day": date.today().isoformat(), "count": 1}
    assert "Aide-moi" not in str(body) and "brouillon" not in str(body)


async def test_the_limit_chosen_in_the_back_office_replaces_the_environment_value(kit):
    kit.platform.settings = {"ai.dailyLimit": 1}
    mine = kit.student()
    c = await kit.conversation(mine)
    assert (await kit.client.post(MESSAGES.format(c), json={"content": "Bonjour"}, headers=mine)).status_code == 200
    refused = await kit.client.post(MESSAGES.format(c), json={"content": "Encore"}, headers=mine)
    assert refused.status_code == 429 and refused.json()["limit"] == 1
    assert (await kit.client.get("/api/v1/ai/usage", headers=mine)).json()["limit"] == 1


async def test_without_identity_the_environment_limit_is_used(kit):
    mine = kit.student()
    await kit.client.get("/api/v1/ai/conversations", headers=mine)  # the signing keys are now known
    kit.platform.identity_down = True
    assert (await kit.client.get("/api/v1/ai/usage", headers=mine)).json()["limit"] == 3
