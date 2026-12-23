"""Turns a run's totals into passed, failed or incomplete."""

from dataclasses import dataclass

from rag_eval.settings import Gate, ProductionTarget

GATED = ("faithfulness", "context_precision")


@dataclass(frozen=True)
class Totals:
    faithfulness: float | None
    context_precision: float | None
    unscored: int
    total: int
    run_limit_reached: bool = False


def gate(totals: Totals, settings: Gate) -> dict:
    status = "incomplete"
    failures = _why_incomplete(totals, settings)
    if not failures:
        failures = _below(totals, settings)
        status = "failed" if failures else "passed"
    return {
        "status": status,
        "faithfulness_min": settings.faithfulness_min,
        "context_precision_min": settings.context_precision_min,
        "failures": failures,
    }


def production_target(totals: Totals, target: ProductionTarget) -> dict:
    scored = totals.faithfulness is not None and totals.context_precision is not None
    return {
        "met": scored and not _below(totals, target),
        "faithfulness_min": target.faithfulness_min,
        "context_precision_min": target.context_precision_min,
    }


def _why_incomplete(totals: Totals, settings: Gate) -> list[str]:
    reasons = [f"{name} has no scored question" for name in GATED if getattr(totals, name) is None]
    if totals.unscored > settings.unscored_max_ratio * totals.total:
        reasons.append(f"{totals.unscored} of {totals.total} questions unscored")
    if totals.run_limit_reached:
        reasons.append("judge request limit reached")
    return reasons


def _below(totals: Totals, minimums) -> list[str]:
    """Unrounded values are compared."""
    failures = []
    for name in GATED:
        value, minimum = getattr(totals, name), getattr(minimums, f"{name}_min")
        if value < minimum:
            failures.append(f"{name} {value} is below {minimum}")
    return failures
