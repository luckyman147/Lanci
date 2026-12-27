"""A fair budget range in TND from what similar opportunities on LANCI offer (story AI-02).
The range is the middle half of the market (25th to 75th percentile of the budget midpoints), rounded to
10 TND. With fewer than three comparable opportunities there is no honest range, so there is none."""
MINIMUM = 3


def suggest_range(budgets: list[list[int]]) -> dict | None:
    if len(budgets) < MINIMUM:
        return None
    mids = sorted((low + high) / 2 for low, high in budgets)
    n = len(mids)
    low, high = (round(mids[i] / 10) * 10 for i in (n // 4, min(n - 1, (3 * n) // 4)))
    return {"min": low, "max": max(low, high), "currency": "TND", "basedOn": n}
