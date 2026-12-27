from app.core.breaker import Breaker


def test_opens_after_the_limit_then_lets_one_call_through_after_the_pause():
    now = [0.0]
    b = Breaker(failures=3, reset_after=30, clock=lambda: now[0])
    for _ in range(2):
        b.failure()
    assert b.allow() and not b.is_open
    b.failure()
    assert b.is_open and not b.allow()
    now[0] = 29
    assert not b.allow()
    now[0] = 30
    assert b.allow() and not b.allow()  # one trial, the others wait for its result
    b.failure()
    assert b.is_open
    now[0] = 61
    assert b.allow()
    b.success()
    assert not b.is_open and b.allow()


def test_a_success_resets_the_count():
    b = Breaker(failures=2)
    b.failure()
    b.success()
    b.failure()
    assert not b.is_open
