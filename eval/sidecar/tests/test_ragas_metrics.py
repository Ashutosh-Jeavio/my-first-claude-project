import asyncio

import pytest

from rag_eval.errors import QuestionError
from rag_eval.ragas_metrics import RagasMetrics
from tests.fakes import SameVector, ScriptedLlm


def metrics(**replies):
    return RagasMetrics(ScriptedLlm(replies), SameVector())


def verdict(statement, value):
    return {"statement": statement, "reason": "r", "verdict": value}


def test_faithfulness_is_the_share_of_supported_statements():
    scorer = metrics(
        StatementGeneratorOutput=[{"statements": ["a", "b"]}],
        NLIStatementOutput=[{"statements": [verdict("a", 1), verdict("b", 0)]}],
    )
    assert asyncio.run(scorer.faithfulness("q", "a b", ["p"])) == pytest.approx(0.5)


def test_context_precision_ranks_useful_passages():
    scorer = metrics(ContextPrecisionOutput=[{"reason": "r", "verdict": 0}, {"reason": "r", "verdict": 1}])
    assert asyncio.run(scorer.context_precision("q", "ref", ["p1", "p2"])) == pytest.approx(0.5)


def test_answer_relevancy_compares_generated_questions():
    scorer = metrics(AnswerRelevanceOutput=[{"question": "q", "noncommittal": 0}] * 3)
    assert asyncio.run(scorer.answer_relevancy("q", "a")) == pytest.approx(1.0)


def test_no_statements_is_no_score_never_zero():
    scorer = metrics(StatementGeneratorOutput=[{"statements": []}])
    with pytest.raises(QuestionError) as raised:
        asyncio.run(scorer.faithfulness("q", "a", ["p"]))
    assert raised.value.code == "NO_SCORE"


def test_ragas_usage_reporting_is_off():
    from ragas._analytics import do_not_track

    assert do_not_track() is True
