"""POST /api/v1/ai/fill: a draft for one field of a form (portfolio project, company page, application message)."""
from typing import Literal
from uuid import UUID

from fastapi import APIRouter, Depends, Request
from pydantic import BaseModel, Field

from app.api.support import container, current
from app.security.principal import Principal

router = APIRouter(prefix="/api/v1/ai", tags=["assistant"])


class FillIn(BaseModel):
    form: Literal["PROJECT_DESCRIPTION", "COMPANY_DESCRIPTION", "APPLICATION_MESSAGE"]
    # what the person already typed in the form; only the fields each form knows are used
    fields: dict[str, str] = Field(default_factory=dict, max_length=10)
    opportunityId: UUID | None = None


@router.post("/fill")
async def fill(body: FillIn, request: Request, who: Principal = Depends(current)):
    return await container(request).fill.write(who, body.form, body.fields, body.opportunityId)
