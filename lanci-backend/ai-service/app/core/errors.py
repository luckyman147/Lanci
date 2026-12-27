"""Errors as application/problem+json, the same shape as the Java services (architecture v1.3, 7.1)."""
import json
import logging
import time
import uuid
from datetime import datetime, timezone
from http import HTTPStatus

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, Response

TYPE_BASE = "https://lanci.tn/problems/"
TRACE_HEADER = "X-Request-Id"
FORMAT_HEADER = "X-Response-Format"
TIME_HEADER = "X-Response-Time"
# answered as they are: liveness probes, the API docs, event streams (checked by content type below)
BARE_PATHS = ("/healthz", "/docs", "/redoc", "/openapi.json")
log = logging.getLogger("lanci.ai")


class ApiError(Exception):
    def __init__(self, status: int, code: str, detail: str, **extras):
        super().__init__(detail)
        self.status, self.code, self.detail, self.extras = status, code, detail, extras


class UpstreamUnavailable(Exception):
    """Another service did not answer in time, or its circuit is open."""


def _raw(request: Request) -> bool:
    return request.headers.get(FORMAT_HEADER, "").lower() == "raw" or request.url.path.startswith(BARE_PATHS)


def _meta(request: Request) -> dict:
    started = getattr(request.state, "started", None)
    ms = int((time.perf_counter() - started) * 1000) if started else 0
    return {"traceId": getattr(request.state, "trace_id", None),
            "timestamp": datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z"),
            "durationMs": ms, "path": request.url.path}


def success(request: Request, status: int, data) -> dict:
    return {"success": True, "status": status, "message": HTTPStatus(status).phrase, "data": data,
            "meta": _meta(request)}


def problem(request: Request, status: int, code: str, detail: str, **extras) -> JSONResponse:
    body = {"type": TYPE_BASE + code.lower().replace("_", "-"), "title": code, "status": status,
            "detail": detail, "code": code, "traceId": getattr(request.state, "trace_id", None), **extras}
    if _raw(request):
        return JSONResponse(body, status_code=status, media_type="application/problem+json")
    envelope = {"success": False, "status": status, "message": detail, "error": body, "meta": _meta(request)}
    return JSONResponse(envelope, status_code=status, headers={TIME_HEADER: f"{envelope['meta']['durationMs']}ms"})


def install(app: FastAPI) -> None:
    @app.middleware("http")
    async def trace(request: Request, call_next):
        request.state.started = time.perf_counter()
        request.state.trace_id = request.headers.get(TRACE_HEADER) or str(uuid.uuid4())
        response = await call_next(request)
        response.headers[TRACE_HEADER] = request.state.trace_id
        if _raw(request):
            return response
        if (response.status_code < 400 and response.status_code != 204
                and response.headers.get("content-type", "").startswith("application/json")):
            raw = b"".join([chunk async for chunk in response.body_iterator])
            body = json.dumps(success(request, response.status_code, json.loads(raw)),
                              ensure_ascii=False, separators=(",", ":")).encode()
            headers = {k: v for k, v in response.headers.items() if k.lower() not in ("content-length", "content-type")}
            response = Response(body, status_code=response.status_code, headers=headers, media_type="application/json")
        response.headers[TIME_HEADER] = f"{_meta(request)['durationMs']}ms"
        return response

    @app.exception_handler(ApiError)
    async def api_error(request: Request, exc: ApiError):
        return problem(request, exc.status, exc.code, exc.detail, **exc.extras)

    @app.exception_handler(RequestValidationError)
    async def invalid(request: Request, exc: RequestValidationError):
        fields = [{"field": ".".join(str(p) for p in e["loc"][1:]), "code": e["type"], "message": e["msg"]}
                  for e in exc.errors()]
        return problem(request, 422, "VALIDATION_FAILED", "The request has invalid fields.", errors=fields)

    @app.exception_handler(Exception)
    async def unexpected(request: Request, exc: Exception):
        log.exception("unexpected error", extra={"traceId": getattr(request.state, "trace_id", None)})
        return problem(request, 500, "INTERNAL_ERROR", "Something went wrong.")
