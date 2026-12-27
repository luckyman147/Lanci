"""LANCI ai-service: the assistant, in its own service (architecture v1.3, ADR-007; ADR-014 for FastAPI)."""
import asyncio
import contextlib
from datetime import timedelta

from fastapi import FastAPI

from app.api import admin, briefs, conversations, fill
from app.config import get_settings
from app.core import errors
from app.discovery.consul import Registration
from app.wiring import Container, build


async def _retention(c: Container) -> None:
    """Conversations are kept 90 days at most (architecture v1.3, 9.2)."""
    while True:
        await c.store.purge_before(c.clock() - timedelta(days=c.retention_days))
        await asyncio.sleep(6 * 3600)


def create_app(container: Container | None = None) -> FastAPI:
    @contextlib.asynccontextmanager
    async def lifespan(app: FastAPI):
        settings = get_settings()
        c = container or await build(settings)
        app.state.c = c
        job = asyncio.create_task(_retention(c))
        # tests hand in a container and never register; a real start registers when Consul is configured
        register = bool(settings.consul_url) and container is None
        discovery = Registration(c.http, settings.consul_url, "ai-service", settings.service_address,
                                 settings.port) if register else None
        announce = asyncio.create_task(discovery.run()) if discovery else None
        yield
        job.cancel()
        if discovery and announce:
            announce.cancel()
            await discovery.deregister()
        await c.close()

    app = FastAPI(title="LANCI ai-service", version="0.1.0", lifespan=lifespan, docs_url="/docs",
                  openapi_url="/openapi.json")
    if container:  # tests hand in a ready container; otherwise the lifespan builds one from the environment
        app.state.c = container
    errors.install(app)
    app.include_router(conversations.router)
    app.include_router(briefs.router)
    app.include_router(fill.router)
    app.include_router(admin.router)

    @app.get("/healthz", include_in_schema=False)
    async def healthz():
        c = app.state.c
        return {"status": "ok", "model": c.model.name, "cache": c.cache.stats()}

    return app


app = create_app()
