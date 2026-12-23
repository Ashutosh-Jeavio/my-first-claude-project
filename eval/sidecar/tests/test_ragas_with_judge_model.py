"""The real RAGAS metrics over the real JudgeModel, with only the Claude client faked."""

import asyncio
from types import SimpleNamespace

import anthropic
import pytest

from rag_eval.errors import CredentialsRejected, QuestionError, RunLimitReached
from rag_eval.judge_model import JudgeModel
from rag_eval.ragas_metrics import RagasMetrics
from rag_eval.settings import load_config
from tests.fakes import SameVector

REPLIES = {
    "StatementGeneratorOutput": {"statements": ["a"]},
    "NLIStatementOutput": {"statements": [{"statement": "a", "reason": "r", "verdict": 1}]},
}


class Client:
    def __init__(self, error=None):
        self.error = error
        self.messages = SimpleNamespace(parse=self.parse)

    async def parse(self, *, output_format, **request):
        if self.error:
            raise self.error
        parsed = output_format.model_validate(REPLIES[output_format.__name__])
        return SimpleNamespace(stop_reason="end_turn", parsed_output=parsed)


def faithfulness(client=None, answer="a", passages=("p",), **limits):
    config = load_config()
    llm = JudgeModel(
        client or Client(),
        model=config.judge.model,
        effort=config.judge.effort,
        limits=config.limits.model_copy(update=limits),
        system_prompt="RULES",
    )
    scorer = RagasMetrics(llm, SameVector())
    return asyncio.run(scorer.faithfulness("q", answer, list(passages)))


def test_ragas_scores_through_the_checked_judge_model():
    assert faithfulness() == pytest.approx(1.0)


def test_the_run_limit_passes_through_ragas():
    with pytest.raises(RunLimitReached):
        faithfulness(max_requests_per_run=1)


def test_a_rejected_key_passes_through_ragas():
    error = anthropic.AuthenticationError.__new__(anthropic.AuthenticationError)
    with pytest.raises(CredentialsRejected):
        faithfulness(Client(error))


@pytest.mark.parametrize("answer,passages", [("", ("p",)), ("a", ())])
def test_input_ragas_refuses_is_no_score_for_that_question_only(answer, passages):
    with pytest.raises(QuestionError) as raised:
        faithfulness(answer=answer, passages=passages)
    assert raised.value.code == "NO_SCORE"
