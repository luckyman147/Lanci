"""Service discovery: tell Consul "I am here" (with a health check) when the service starts, say goodbye when it
stops. The gateway (nginx) finds healthy instances by name through Consul; an instance that crashes drops out
because its health check fails. If Consul is not there yet the service keeps trying and never fails to start."""
import asyncio
import logging
import socket
from collections.abc import Awaitable, Callable

import httpx

log = logging.getLogger("lanci.ai.discovery")


class Registration:
    def __init__(self, http: httpx.AsyncClient, consul_url: str, name: str, address: str, port: int,
                 sleep: Callable[[float], Awaitable] = asyncio.sleep):
        self._http, self._consul, self._sleep = http, consul_url.rstrip("/"), sleep
        self.name, self.port = name, port
        self.address = address or socket.gethostbyname(socket.gethostname())
        self.registered = False

    @property
    def id(self) -> str:
        """Stable for this address and port: registering twice never makes two entries."""
        return f"{self.name}-{self.address}-{self.port}"

    def payload(self) -> dict:
        return {"ID": self.id, "Name": self.name, "Address": self.address, "Port": self.port, "Tags": ["lanci"],
                "Check": {"HTTP": f"http://{self.address}:{self.port}/healthz", "Interval": "10s", "Timeout": "2s",
                          "DeregisterCriticalServiceAfter": "1m"}}

    async def _put(self, path: str, body: dict | None = None) -> bool:
        try:
            response = await self._http.put(self._consul + path, json=body, timeout=3)
            return response.status_code == 200
        except httpx.HTTPError:
            return False

    async def register(self) -> bool:
        self.registered = await self._put("/v1/agent/service/register", self.payload())
        if self.registered:
            log.info("registered in Consul as %s at %s:%s", self.name, self.address, self.port)
        return self.registered

    async def run(self) -> None:
        """Retry every 5 seconds until Consul answers."""
        while not await self.register():
            log.warning("Consul is not reachable at %s; will retry", self._consul)
            await self._sleep(5)

    async def deregister(self) -> None:
        if self.registered and await self._put(f"/v1/agent/service/deregister/{self.id}"):
            log.info("removed from Consul: %s", self.id)
            self.registered = False
