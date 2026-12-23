"""Compares a run with two baselines (design D11)."""

from rag_eval.errors import InputError
from rag_eval.gate import GATED
from rag_eval.scoring import JUDGE_NAMES, RAGAS_NAMES

SAME_IN_EVERY_RUN = ("judge_model", "effort", "ragas_version", "dataset_size")
BASELINES = 2


def compare(baselines: list[dict], candidate: dict) -> dict:
    if len(baselines) != BASELINES:
        raise InputError("Give exactly two baselines")
    try:
        _check_comparable([*baselines, candidate])
        metrics = {name: _difference(name, "ragas", baselines, candidate) for name in RAGAS_NAMES}
        for name in JUDGE_NAMES:
            metrics[f"judge_{name}"] = _difference(name, "judge", baselines, candidate)
    except (KeyError, TypeError) as error:
        raise InputError("A metrics file lacks a field or a score") from error
    return {"metrics": metrics, "worse": any(metrics[name]["worse"] for name in GATED)}


def _check_comparable(runs: list[dict]) -> None:
    if any(run["gate"]["status"] == "incomplete" for run in runs):
        raise InputError("An incomplete run can't be compared")
    for key in SAME_IN_EVERY_RUN:
        if len({run["run"][key] for run in runs}) != 1:
            raise InputError(f"The runs differ in {key}, so they can't be compared")


def _difference(name: str, group: str, baselines: list[dict], candidate: dict) -> dict:
    first, second = (run[group][name] for run in baselines)
    mean, spread = (first + second) / BASELINES, abs(first - second)
    value = candidate[group][name]
    result = {
        "baseline_mean": mean,
        "baseline_spread": spread,
        "candidate": value,
        "difference": value - mean,
    }
    if group == "ragas" and name in GATED:
        result["worse"] = value < mean - spread
    return result
