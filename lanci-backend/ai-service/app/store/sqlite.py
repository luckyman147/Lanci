"""SQLite storage: its own file, so the assistant owns its data like every LANCI service (ADR-014 explains
why this is not PostgreSQL yet). The quota is one atomic statement, so two parallel messages cannot both
take the last slot."""
import uuid
from datetime import date, datetime, timedelta, timezone
from uuid import UUID

import aiosqlite

from app.store.port import Conversation, StoredMessage

SCHEMA = """
CREATE TABLE IF NOT EXISTS conversations (id TEXT PRIMARY KEY, user_id TEXT NOT NULL, purpose TEXT NOT NULL,
  created_at TEXT NOT NULL);
CREATE INDEX IF NOT EXISTS conversations_user ON conversations (user_id, created_at);
CREATE TABLE IF NOT EXISTS messages (id TEXT PRIMARY KEY, conversation_id TEXT NOT NULL
  REFERENCES conversations (id) ON DELETE CASCADE, role TEXT NOT NULL, content TEXT NOT NULL,
  prompt_version TEXT, tokens INTEGER NOT NULL, created_at TEXT NOT NULL);
CREATE INDEX IF NOT EXISTS messages_conversation ON messages (conversation_id, created_at);
CREATE TABLE IF NOT EXISTS daily_usage (user_id TEXT NOT NULL, day TEXT NOT NULL, count INTEGER NOT NULL,
  PRIMARY KEY (user_id, day));
-- the 6-hourly purge of old conversations and old usage rows, and the per-day counters of the monitor page
CREATE INDEX IF NOT EXISTS conversations_created ON conversations (created_at);
CREATE INDEX IF NOT EXISTS messages_created ON messages (created_at);
CREATE INDEX IF NOT EXISTS daily_usage_day ON daily_usage (day);
"""


def _now() -> datetime:
    return datetime.now(timezone.utc)


class SqliteStore:
    def __init__(self, db: aiosqlite.Connection):
        self._db = db

    @classmethod
    async def open(cls, path: str) -> "SqliteStore":
        db = await aiosqlite.connect(path)
        await db.execute("PRAGMA foreign_keys = ON")
        await db.executescript(SCHEMA)
        await db.commit()
        return cls(db)

    async def create_conversation(self, user_id: UUID, purpose: str) -> Conversation:
        conv = Conversation(uuid.uuid4(), user_id, purpose, _now())
        await self._db.execute("INSERT INTO conversations VALUES (?, ?, ?, ?)",
                               (str(conv.id), str(user_id), purpose, conv.created_at.isoformat()))
        await self._db.commit()
        return conv

    @staticmethod
    def _conv(row) -> Conversation:
        return Conversation(UUID(row[0]), UUID(row[1]), row[2], datetime.fromisoformat(row[3]))

    async def conversation(self, user_id: UUID, conversation_id: UUID) -> Conversation | None:
        async with self._db.execute("SELECT id, user_id, purpose, created_at FROM conversations "
                                    "WHERE id = ? AND user_id = ?", (str(conversation_id), str(user_id))) as cur:
            row = await cur.fetchone()
        return self._conv(row) if row else None

    async def conversations(self, user_id: UUID) -> list[Conversation]:
        async with self._db.execute("SELECT id, user_id, purpose, created_at FROM conversations "
                                    "WHERE user_id = ? ORDER BY created_at DESC LIMIT 100", (str(user_id),)) as cur:
            return [self._conv(r) async for r in cur]

    async def messages(self, conversation_id: UUID, last: int = 50) -> list[StoredMessage]:
        async with self._db.execute(
                "SELECT id, role, content, prompt_version, created_at FROM (SELECT rowid AS rid, * FROM messages "
                "WHERE conversation_id = ? ORDER BY rid DESC LIMIT ?) ORDER BY rid",
                (str(conversation_id), last)) as cur:
            return [StoredMessage(UUID(r[0]), r[1], r[2], r[3], datetime.fromisoformat(r[4])) async for r in cur]

    async def add_message(self, conversation_id: UUID, role: str, content: str, prompt_version: str | None,
                          tokens: int) -> StoredMessage:
        msg = StoredMessage(uuid.uuid4(), role, content, prompt_version, _now())
        await self._db.execute("INSERT INTO messages VALUES (?, ?, ?, ?, ?, ?, ?)",
                               (str(msg.id), str(conversation_id), role, content, prompt_version, tokens,
                                msg.created_at.isoformat()))
        await self._db.commit()
        return msg

    async def delete_conversation(self, user_id: UUID, conversation_id: UUID) -> bool:
        cur = await self._db.execute("DELETE FROM conversations WHERE id = ? AND user_id = ?",
                                     (str(conversation_id), str(user_id)))
        await self._db.commit()
        return cur.rowcount > 0

    async def take_quota(self, user_id: UUID, day: date, limit: int) -> int | None:
        """One statement: count the message, unless the limit is already reached (then no row comes back)."""
        if limit < 1:
            return None
        cur = await self._db.execute(
            "INSERT INTO daily_usage (user_id, day, count) VALUES (?, ?, 1) "
            "ON CONFLICT (user_id, day) DO UPDATE SET count = count + 1 WHERE count < ? RETURNING count",
            (str(user_id), day.isoformat(), int(limit)))
        row = await cur.fetchone()
        await self._db.commit()
        return row[0] if row else None

    async def refund_quota(self, user_id: UUID, day: date) -> None:
        await self._db.execute("UPDATE daily_usage SET count = count - 1 WHERE user_id = ? AND day = ? "
                               "AND count > 0", (str(user_id), day.isoformat()))
        await self._db.commit()

    async def used(self, user_id: UUID, day: date) -> int:
        async with self._db.execute("SELECT count FROM daily_usage WHERE user_id = ? AND day = ?",
                                    (str(user_id), day.isoformat())) as cur:
            row = await cur.fetchone()
        return row[0] if row else 0

    async def _rows(self, sql: str, params: tuple = ()) -> list:
        async with self._db.execute(sql, params) as cur:
            return list(await cur.fetchall())

    async def stats(self, today: date, daily_limit: int, days: int = 14) -> dict:
        conversations = (await self._rows("SELECT count(*) FROM conversations"))[0][0]
        by_purpose = {r[0]: r[1] for r in await self._rows("SELECT purpose, count(*) FROM conversations GROUP BY purpose")}
        messages, tokens = (await self._rows("SELECT count(*), coalesce(sum(tokens), 0) FROM messages"))[0]
        first = today - timedelta(days=days - 1)
        # a range on the indexed timestamp (ISO text sorts like time), not a function of every row
        counted = {r[0]: r[1] for r in await self._rows(
            "SELECT substr(created_at, 1, 10) AS d, count(*) FROM messages WHERE created_at >= ? AND role = 'user' "
            "GROUP BY d", (first.isoformat(),))}
        per_day = [{"day": (first + timedelta(days=i)).isoformat(),
                    "count": counted.get((first + timedelta(days=i)).isoformat(), 0)} for i in range(days)]
        active, used = (await self._rows("SELECT count(*), coalesce(sum(count), 0) FROM daily_usage "
                                         "WHERE day = ? AND count > 0", (today.isoformat(),)))[0]
        at_limit = (await self._rows("SELECT count(*) FROM daily_usage WHERE day = ? AND count >= ?",
                                     (today.isoformat(), daily_limit)))[0][0]
        return {"conversations": {"total": conversations, "byPurpose": by_purpose},
                "messages": {"total": messages, "estimatedTokens": tokens, "perDay": per_day},
                "today": {"day": today.isoformat(), "activeUsers": active, "messages": used,
                          "usersAtLimit": at_limit}}

    async def purge_before(self, cutoff: datetime) -> int:
        cur = await self._db.execute("DELETE FROM conversations WHERE created_at < ?", (cutoff.isoformat(),))
        await self._db.execute("DELETE FROM daily_usage WHERE day < ?", (cutoff.date().isoformat(),))
        await self._db.commit()
        return cur.rowcount

    async def close(self) -> None:
        await self._db.close()
