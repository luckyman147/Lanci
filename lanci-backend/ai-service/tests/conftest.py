import pytest

from tests.support.harness import make_kit


@pytest.fixture
async def kit():
    k = await make_kit()
    yield k
    await k.client.aclose()
    await k.container.close()
