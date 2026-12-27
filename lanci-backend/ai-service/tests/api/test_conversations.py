"""Who may use the assistant, and how conversations are owned (AI-01, AI-05, A-05 for this service)."""
import uuid

C = "/api/v1/ai/conversations"


async def test_no_token_is_401_problem_json(kit):
    r = await kit.client.post(C, json={"purpose": "student_help"})
    assert r.status_code == 401
    assert r.headers["content-type"].startswith("application/problem+json")
    assert r.json()["code"] == "UNAUTHORIZED" and r.json()["traceId"]
    assert r.headers["x-request-id"] == r.json()["traceId"]


async def test_bad_tokens_are_401(kit):
    for header in ["Bearer nonsense", "Basic abc", "Bearer " + kit.keys.mint(ttl=-120),
                   "Bearer " + kit.keys.mint(use="enrolment")]:
        r = await kit.client.get(C, headers={"Authorization": header})
        assert r.status_code == 401, header


async def test_token_signed_by_another_key_is_401(kit):
    from tests.support.keys import Keys
    forged = Keys(kid="k1").mint()  # same key id, different private key
    assert (await kit.client.get(C, headers={"Authorization": "Bearer " + forged})).status_code == 401


async def test_permissions_decide_who_gets_which_assistant(kit):
    post = lambda h, p: kit.client.post(C, json={"purpose": p}, headers=h)
    assert (await post(kit.student(), "student_help")).status_code == 201
    assert (await post(kit.business(), "business_brief")).status_code == 201
    assert (await post(kit.student(), "business_brief")).status_code == 403
    assert (await post(kit.business(), "student_help")).status_code == 403
    nobody = kit.student(roles=("SUPPORT",), perms=["user:read"])
    assert (await post(nobody, "student_help")).status_code == 403
    assert (await kit.client.get("/api/v1/ai/usage", headers=nobody)).status_code == 403


async def test_unknown_purpose_is_a_validation_problem(kit):
    r = await kit.client.post(C, json={"purpose": "poems"}, headers=kit.student())
    assert r.status_code == 422 and r.json()["code"] == "VALIDATION_FAILED"
    assert r.json()["errors"][0]["field"] == "purpose"


async def test_conversations_belong_to_their_owner(kit):
    mine, other = kit.student(), kit.student()
    cid = await kit.conversation(mine)
    assert [c["id"] for c in (await kit.client.get(C, headers=mine)).json()] == [cid]
    assert (await kit.client.get(C, headers=other)).json() == []
    assert (await kit.client.get(f"{C}/{cid}", headers=other)).status_code == 404
    assert (await kit.client.delete(f"{C}/{cid}", headers=other)).status_code == 404
    r = await kit.client.post(f"{C}/{cid}/messages", json={"content": "salut"}, headers=other)
    assert r.status_code == 404


async def test_user_can_read_then_delete_their_history(kit):
    h = kit.student()
    cid = await kit.conversation(h)
    await kit.client.post(f"{C}/{cid}/messages", json={"content": "Bonjour"}, headers=h)
    detail = (await kit.client.get(f"{C}/{cid}", headers=h)).json()
    assert [m["role"] for m in detail["messages"]] == ["user", "assistant"]
    assert detail["messages"][1]["promptVersion"] == "student-help.v1"
    assert (await kit.client.delete(f"{C}/{cid}", headers=h)).status_code == 204
    assert (await kit.client.get(f"{C}/{cid}", headers=h)).status_code == 404
    assert (await kit.client.get(C, headers=h)).json() == []


async def test_unknown_conversation_and_bad_id(kit):
    h = kit.student()
    assert (await kit.client.get(f"{C}/{uuid.uuid4()}", headers=h)).status_code == 404
    assert (await kit.client.get(f"{C}/not-a-uuid", headers=h)).status_code == 422


async def test_health_shows_model_and_cache_counters(kit):
    body = (await kit.client.get("/healthz")).json()
    assert body == {"status": "ok", "model": "scripted", "cache": {"hits": 0, "misses": 0}}


async def test_unexpected_error_is_a_clean_500(kit):
    async def boom(*a, **k):
        raise RuntimeError("secret detail")
    kit.container.store.conversations = boom
    r = await kit.client.get(C, headers=kit.student())
    assert r.status_code == 500 and "secret" not in r.text and r.json()["code"] == "INTERNAL_ERROR"
