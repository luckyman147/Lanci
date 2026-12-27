"""/api/v1/ai: conversations and messages (AI-01), the daily allowance (AI-03), delete my history (AI-05)."""
from collections.abc import AsyncIterator
from typing import Literal
from uuid import UUID

from fastapi import APIRouter, Depends, Request, Response
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from app.api.support import container, current, sse
from app.chat.context import PURPOSES
from app.chat.service import Reply, today
from app.core.errors import ApiError
from app.model.port import ModelUnavailable
from app.security.principal import Principal

router = APIRouter(prefix="/api/v1/ai", tags=["assistant"])


class ConversationIn(BaseModel):
    purpose: Literal["student_help", "business_brief"]


class MessageIn(BaseModel):
    content: str = Field(min_length=1, max_length=2000)
    opportunityId: UUID | None = None  # talk about this opportunity (the user chose to share it)
    shareProfile: bool = False  # share school and field of study (a verified student's own choice)


def _conversation(c) -> dict:
    return {"id": str(c.id), "purpose": c.purpose, "createdAt": c.created_at.isoformat()}


@router.post("/conversations", status_code=201)
async def create(body: ConversationIn, request: Request, who: Principal = Depends(current)):
    who.require(PURPOSES[body.purpose][1])
    return _conversation(await container(request).store.create_conversation(who.user_id, body.purpose))


@router.get("/conversations")
async def mine(request: Request, who: Principal = Depends(current)):
    return [_conversation(c) for c in await container(request).store.conversations(who.user_id)]


@router.get("/conversations/{conversation_id}")
async def one(conversation_id: UUID, request: Request, who: Principal = Depends(current)):
    store = container(request).store
    conv = await store.conversation(who.user_id, conversation_id)
    if conv is None:
        raise ApiError(404, "NOT_FOUND", "Conversation not found.")
    return {**_conversation(conv), "messages": [
        {"id": str(m.id), "role": m.role, "content": m.content, "promptVersion": m.prompt_version,
         "createdAt": m.created_at.isoformat()} for m in await store.messages(conv.id)]}


@router.delete("/conversations/{conversation_id}", status_code=204)
async def delete(conversation_id: UUID, request: Request, who: Principal = Depends(current)):
    if not await container(request).store.delete_conversation(who.user_id, conversation_id):
        raise ApiError(404, "NOT_FOUND", "Conversation not found.")
    return Response(status_code=204)


@router.get("/usage")
async def usage(request: Request, who: Principal = Depends(current)):
    c = container(request)
    if not who.perms & {p for _, p in PURPOSES.values()}:
        raise ApiError(403, "FORBIDDEN", "You are not allowed to do this.")
    day = today(c.clock)
    used = await c.store.used(who.user_id, day)
    limit = await c.rules.daily()
    return {"day": day.isoformat(), "limit": limit, "used": used, "remaining": max(0, limit - used)}


async def _events(reply: Reply) -> AsyncIterator[bytes]:
    try:
        async for piece in reply.pieces:
            yield sse("delta", {"text": piece})
        yield sse("done", await reply.done())
    except ModelUnavailable:
        yield sse("error", {"code": "MODEL_UNAVAILABLE"})


@router.post("/conversations/{conversation_id}/messages")
async def send(conversation_id: UUID, body: MessageIn, request: Request, who: Principal = Depends(current)):
    reply = await container(request).chat.start(who, conversation_id, body.content, body.opportunityId,
                                                body.shareProfile)
    if "text/event-stream" in request.headers.get("accept", ""):
        return StreamingResponse(_events(reply), media_type="text/event-stream",
                                 headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"})
    try:
        text = "".join([piece async for piece in reply.pieces])
    except ModelUnavailable as error:
        raise ApiError(503, "MODEL_UNAVAILABLE", "The assistant is not available right now.") from error
    return {"text": text, **await reply.done()}
