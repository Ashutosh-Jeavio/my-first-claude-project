# tests/test_compare.py
import pytest

from rag_eval.compare import compare
from rag_eval.errors import InputError


def run(faithfulness, precision=0.9, status="passed", model="claude-sonnet-5-6", size=34):
    return {"run": {"judge_model": model, "effort": "medium", "ragas_version": "0.4.4", "dataset_size": size},
            "ragas": {"faithfulness": faithfulness, "context_precision": precision, "answer_relevancy": 0.9},
            "judge": {"faithfulness": 4.0, "completeness": 4.0, "appropriate_uncertainty": 4.0},
            "gate": {"status": status}}


@pytest.mark.parametrize("candidate,worse", [(0.70, True), (0.87, False), (0.95, False)])
def test_worse_means_below_the_mean_by_more_than_the_baselines_differ(candidate, worse):
    result = compare([run(0.88), run(0.92)], run(candidate))
    assert result["metrics"]["faithfulness"]["worse"] is worse and result["worse"] is worse
    assert result["metrics"]["faithfulness"]["baseline_mean"] == pytest.approx(0.90)


def test_only_the_gated_scores_decide():
    result = compare([run(0.9), run(0.9)], run(0.9))
    assert "worse" not in result["metrics"]["answer_relevancy"] and result["worse"] is False


@pytest.mark.parametrize("candidate", [
    run(0.9, status="incomplete"), run(0.9, model="claude-opus-5-6"), run(0.9, size=33)])
def test_runs_that_cannot_be_compared_are_refused(candidate):
    with pytest.raises(InputError):
        compare([run(0.9), run(0.9)], candidate)


def test_exactly_two_baselines():
    with pytest.raises(InputError):
        compare([run(0.9)], run(0.9))
