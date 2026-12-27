"""The business brief helper (AI-02) and its cache."""
from datetime import timedelta

B = "/api/v1/ai/briefs"
IDEA = {"idea": "Un logo pour mon café de quartier", "type": "LOGO", "city": "Tunis"}


async def test_only_businesses_may_ask_for_a_brief(kit):
    assert (await kit.client.post(B, json=IDEA)).status_code == 401
    assert (await kit.client.post(B, json=IDEA, headers=kit.student())).status_code == 403


async def test_brief_has_title_description_and_a_budget_from_the_market(kit):
    kit.model.chunks = ["TITLE: Logo pour un café\n", "DESCRIPTION: Nous cherchons un logo simple. Livrables: SVG."]
    r = await kit.client.post(B, json=IDEA, headers=kit.business())
    body = r.json()
    assert r.status_code == 200 and body["title"] == "Logo pour un café"
    assert body["description"].startswith("Nous cherchons un logo")
    assert body["budget"] == {"min": 200, "max": 300, "currency": "TND", "basedOn": 4}  # middle half of 150..300
    assert "200 to 300 TND" in kit.model.last_system
    assert kit.platform.last_query == {"type": "LOGO", "city": "Tunis", "size": "50"}


async def test_same_idea_is_answered_from_the_cache(kit):
    h = kit.business()
    first = (await kit.client.post(B, json=IDEA, headers=h)).json()
    again = (await kit.client.post(B, json={**IDEA, "idea": "  un LOGO pour mon café   de quartier "}, headers=h)).json()
    assert (first["cached"], again["cached"]) == (False, True)
    assert again["title"] == first["title"]
    assert kit.model.calls == 1 and kit.platform.calls["budgets"] == 1  # the market list is cached too
    assert (await kit.client.get("/healthz")).json()["cache"]["hits"] >= 2
    other = (await kit.client.post(B, json={**IDEA, "idea": "Un site web"}, headers=h)).json()
    assert other["cached"] is False and kit.model.calls == 2


async def test_cache_entry_expires(kit):
    h = kit.business()
    await kit.client.post(B, json=IDEA, headers=h)
    kit.container.cache.backend._clock = lambda: 1e12  # an hour later and more
    assert (await kit.client.post(B, json=IDEA, headers=h)).json()["cached"] is False


async def test_a_cached_answer_still_counts_toward_the_daily_limit(kit):
    h = kit.business()
    for _ in range(3):
        assert (await kit.client.post(B, json=IDEA, headers=h)).status_code == 200
    r = await kit.client.post(B, json=IDEA, headers=h)
    assert r.status_code == 429
    kit.clock.now += timedelta(days=1)
    assert (await kit.client.post(B, json=IDEA, headers=h)).status_code == 200


async def test_too_few_comparable_jobs_means_no_budget_not_a_guess(kit):
    kit.platform.items = kit.platform.items[:2]
    assert (await kit.client.post(B, json=IDEA, headers=kit.business())).json()["budget"] is None
    kit.platform.market_down = True
    r = await kit.client.post(B, json={**IDEA, "city": "Sfax"}, headers=kit.business())
    assert r.status_code == 200 and r.json()["budget"] is None


async def test_guards_and_validation_apply_to_briefs_too(kit):
    h = kit.business()
    r = await kit.client.post(B, json={"idea": "mon cin 01234567"}, headers=h)
    assert r.status_code == 422 and r.json()["reason"] == "CIN_DETECTED"
    assert (await kit.client.post(B, json={"idea": "ab"}, headers=h)).status_code == 422
    assert (await kit.client.post(B, json={"idea": "un logo", "type": "MUSIC"}, headers=h)).status_code == 422


async def test_provider_failure_is_503_and_not_cached_or_counted(kit):
    h = kit.business()
    kit.model.fail_at = 0
    assert (await kit.client.post(B, json=IDEA, headers=h)).status_code == 503
    assert (await kit.client.get("/api/v1/ai/usage", headers=h)).json()["used"] == 0
    kit.model.fail_at = None
    assert (await kit.client.post(B, json=IDEA, headers=h)).json()["cached"] is False
