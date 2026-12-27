"""Every JSON answer has the same shape; the bare format is one header away."""

C = "/api/v1/ai/conversations"
ENVELOPE = {"X-Response-Format": "envelope"}


async def test_a_success_carries_status_message_data_and_the_response_time(kit):
    r = await kit.client.post(C, json={"purpose": "student_help"}, headers={**kit.student(), **ENVELOPE})
    body = r.json()
    assert r.status_code == 201
    assert body["success"] is True and body["status"] == 201 and body["message"] == "Created"
    assert body["data"]["id"] and "error" not in body
    assert body["meta"]["traceId"] == r.headers["x-request-id"]
    assert body["meta"]["durationMs"] >= 0 and body["meta"]["path"] == C and body["meta"]["timestamp"]
    assert r.headers["x-response-time"].endswith("ms")


async def test_an_error_carries_the_code_the_message_and_the_trace_id(kit):
    r = await kit.client.post(C, json={"purpose": "student_help"}, headers=ENVELOPE)
    body = r.json()
    assert r.status_code == 401
    assert r.headers["content-type"].startswith("application/json")
    assert body["success"] is False and body["status"] == 401 and body["message"]
    assert body["error"]["code"] == "UNAUTHORIZED" and "data" not in body
    assert body["meta"]["traceId"] == r.headers["x-request-id"]


async def test_a_validation_error_lists_the_fields(kit):
    r = await kit.client.post(C, json={"purpose": "poems"}, headers={**kit.student(), **ENVELOPE})
    body = r.json()
    assert r.status_code == 422 and body["success"] is False
    assert body["error"]["code"] == "VALIDATION_FAILED" and body["error"]["errors"]


async def test_the_bare_format_gives_the_old_bodies(kit):
    ok = await kit.client.post(C, json={"purpose": "student_help"}, headers={**kit.student(), "X-Response-Format": "raw"})
    assert "success" not in ok.json() and ok.json()["id"]
    bad = await kit.client.post(C, json={"purpose": "student_help"}, headers={"X-Response-Format": "raw"})
    assert bad.headers["content-type"].startswith("application/problem+json") and bad.json()["code"] == "UNAUTHORIZED"


async def test_a_deleted_resource_stays_bodyless_and_the_health_probe_stays_bare(kit):
    headers = {**kit.student(), **ENVELOPE}
    made = (await kit.client.post(C, json={"purpose": "student_help"}, headers=headers)).json()["data"]["id"]
    gone = await kit.client.delete(f"{C}/{made}", headers=headers)
    assert gone.status_code == 204 and gone.content == b""
    health = await kit.client.get("/healthz", headers=ENVELOPE)
    assert health.status_code == 200 and "success" not in health.json()
