"""Shared by the routes: the container, the signed-in caller, and server-sent events."""
import json

from fastapi import Request

from app.security.principal import Principal
from app.wiring import Container


def container(request: Request) -> Container:
    return request.app.state.c


async def current(request: Request) -> Principal:
    return await container(request).auth.authenticate(request.headers.get("authorization"))


def sse(event: str, data: dict) -> bytes:
    return f"event: {event}\ndata: {json.dumps(data, ensure_ascii=False)}\n\n".encode()
