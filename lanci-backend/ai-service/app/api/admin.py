"""/api/v1/ai/admin: what staff may see about the assistant. Counters only: never a conversation, never a user."""
from fastapi import APIRouter, Depends, Request

from app.api.support import container, current
from app.chat.service import today
from app.security.principal import Principal

router = APIRouter(prefix="/api/v1/ai/admin", tags=["admin"])


@router.get("/stats")
async def stats(request: Request, who: Principal = Depends(current)):
    who.require("audit:read")
    c = container(request)
    limit = await c.rules.daily()
    data = await c.store.stats(today(c.clock), limit)
    return {**data, "dailyLimit": limit, "provider": c.info.get("provider"), "model": c.info.get("model"),
            "cache": c.cache.stats()}
