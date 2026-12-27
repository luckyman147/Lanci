"""POST /api/v1/ai/briefs: a brief ready to post, and a fair budget range in TND (story AI-02)."""
from typing import Literal

from fastapi import APIRouter, Depends, Request
from pydantic import BaseModel, Field

from app.api.support import container, current
from app.security.principal import Principal

router = APIRouter(prefix="/api/v1/ai", tags=["assistant"])


class BriefIn(BaseModel):
    idea: str = Field(min_length=3, max_length=1000)
    type: Literal["LOGO", "SOCIAL", "WEB", "PHOTO", "PRINT", "VIDEO"] | None = None
    city: str | None = Field(default=None, max_length=60)


@router.post("/briefs")
async def create(body: BriefIn, request: Request, who: Principal = Depends(current)):
    return await container(request).briefs.create(who, body.idea, body.type, body.city)
