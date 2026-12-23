# tests/test_scoring.py
import asyncio

import pytest

from rag_eval.collect import AnswerRecord
from rag_eval.errors import QuestionError, RunLimitReached
from rag_eval.judge import JudgeReply
from rag_eval.scoring import build_metrics, plan_for, score_answers, strip_sources
from rag_eval.settings import load_config

REFUSAL = "I don't have enough information to answer this."


def record(number, answerable=True, refusal=False, passages=("p",), error=None):
    return AnswerRecord(id=f"q{number:02d}", question="q", ground_truth_answer="ref",
                        is_answerable=answerable, answer=REFUSAL if refusal else "A. [Sources: 1]",
                        is_refusal=refusal, passages=list(passages), request_id="r", latency_ms=1,
                        error=error)


class Metrics:
    def __init__(self, fail=None):
        self.fail, self.answers = fail, []

    async def faithfulness(self, question, answer, passages):
        self.answers.append(answer)
        return 1.0

    async def context_precision(self, question, reference, passages):
        if self.fail:
            raise self.fail
        return 1.0 if len(passages) == 1 else 0.5

    async def answer_relevancy(self, question, answer):
        return 0.9


class Llm:
    async def agenerate(self, prompt, response_model, instructions=None):
        return JudgeReply(faithfulness=5, completeness=4, appropriate_uncertainty=3, reasoning="r")


def run(records, metrics=None):
    result = asyncio.run(score_answers(records, metrics or Metrics(), Llm(), 4))
    return build_metrics({"label": "t"}, records, result, load_config())


@pytest.mark.parametrize("answerable,refusal,has_passages,expected", [
    (True, False, True, ("score", "score", "score")),
    (True, True, True, ("omit", "score", "zero")),
    (True, True, False, ("omit", "zero", "zero")),
    (False, True, True, ("omit", "omit", "omit")),
    (False, False, True, ("score", "omit", "omit")),
])
def test_what_is_scored(answerable, refusal, has_passages, expected):
    plan = plan_for(answerable, refusal, has_passages)
    assert (plan.faithfulness, plan.context_precision, plan.answer_relevancy) == expected


def test_the_sources_line_is_removed():
    assert strip_sources("Up to 35 credits. [Sources: 1, 2]") == "Up to 35 credits."


def test_means_refusals_and_judge_aggregates():
    metrics = Metrics()
    out = run([record(1), record(2, refusal=True, passages=("a", "b")),
               record(3, refusal=True, passages=()), record(4, answerable=False, refusal=True),
               record(5, answerable=False)], metrics)
    assert out["ragas"] == {"faithfulness": 1.0, "context_precision": 0.5,
                            "answer_relevancy": pytest.approx(0.3)}
    assert out["judge"] == {"faithfulness": 5, "completeness": 4, "appropriate_uncertainty": 3}
    assert out["refusals"] == {"correct": 1, "wrong": 2, "missed": 1}
    assert metrics.answers == ["A.", "A."]


def test_a_question_missing_one_score_is_left_out_of_every_mean():
    out = run([record(1), record(2, error="HTTP_422")],
              Metrics(fail=QuestionError("NO_SCORE")))
    assert out["unscored"] == [{"id": "q01", "reason": "NO_SCORE"}, {"id": "q02", "reason": "HTTP_422"}]
    assert out["ragas"]["faithfulness"] is None and out["gate"]["status"] == "incomplete"


def test_when_every_answerable_question_is_refused_the_run_is_incomplete():
    out = run([record(n, refusal=True, passages=()) for n in range(1, 4)])
    assert out["unscored"] == [] and out["ragas"]["context_precision"] == 0
    assert out["gate"]["status"] == "incomplete"
    assert "faithfulness has no scored question" in out["gate"]["failures"]


def test_the_request_limit_leaves_the_run_incomplete():
    out = run([record(1)], Metrics(fail=RunLimitReached()))
    assert out["unscored"] == [{"id": "q01", "reason": "RUN_LIMIT"}]
    assert out["gate"]["status"] == "incomplete"
