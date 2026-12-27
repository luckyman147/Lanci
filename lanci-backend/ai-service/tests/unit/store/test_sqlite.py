import asyncio
import uuid
from datetime import date, datetime, timedelta, timezone

import pytest

from app.store.sqlite import SqliteStore

DAY = date(2030, 1, 1)


@pytest.fixture
async def store():
    s = await SqliteStore.open(":memory:")
    yield s
    await s.close()


async def test_messages_come_back_in_order_and_only_the_last_n(store):
    user = uuid.uuid4()
    conv = await store.create_conversation(user, "student_help")
    for i in range(5):
        await store.add_message(conv.id, "user", f"m{i}", None, 1)
    assert [m.content for m in await store.messages(conv.id)] == ["m0", "m1", "m2", "m3", "m4"]
    assert [m.content for m in await store.messages(conv.id, last=2)] == ["m3", "m4"]


async def test_conversations_are_scoped_to_their_owner_and_deleted_with_their_messages(store):
    a, b = uuid.uuid4(), uuid.uuid4()
    conv = await store.create_conversation(a, "student_help")
    await store.add_message(conv.id, "user", "hi", None, 1)
    assert await store.conversation(b, conv.id) is None and not await store.delete_conversation(b, conv.id)
    assert [c.id for c in await store.conversations(a)] == [conv.id]
    assert await store.delete_conversation(a, conv.id)
    assert await store.messages(conv.id) == [] and await store.conversations(a) == []


async def test_quota_stops_at_the_limit_and_parallel_calls_cannot_exceed_it(store):
    user = uuid.uuid4()
    results = await asyncio.gather(*[store.take_quota(user, DAY, 5) for _ in range(12)])
    assert sorted(r for r in results if r is not None) == [1, 2, 3, 4, 5] or len([r for r in results if r]) == 5
    assert await store.used(user, DAY) == 5 and await store.take_quota(user, DAY, 5) is None
    await store.refund_quota(user, DAY)
    assert await store.used(user, DAY) == 4
    assert await store.take_quota(user, DAY + timedelta(days=1), 5) == 1  # a new day starts again
    await store.refund_quota(uuid.uuid4(), DAY)  # nothing to refund is fine


async def test_conversations_older_than_the_retention_are_purged(store):
    user = uuid.uuid4()
    old = await store.create_conversation(user, "student_help")
    await store._db.execute("UPDATE conversations SET created_at = ? WHERE id = ?",
                            ((datetime.now(timezone.utc) - timedelta(days=91)).isoformat(), str(old.id)))
    fresh = await store.create_conversation(user, "student_help")
    await store.take_quota(user, date(2000, 1, 1), 5)
    assert await store.purge_before(datetime.now(timezone.utc) - timedelta(days=90)) == 1
    assert [c.id for c in await store.conversations(user)] == [fresh.id]
    assert await store.used(user, date(2000, 1, 1)) == 0
