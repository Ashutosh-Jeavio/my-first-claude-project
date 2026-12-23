"""The design's scoring rules, and the shape of metrics.json."""

import asyncio
import logging
import math
import re
from dataclasses import dataclass

from rag_eval.collect import AnswerRecord
from rag_eval.errors import QuestionError, RunLimitReached
from rag_eval.gate import Totals, gate, production_target
from rag_eval.judge import judge
from rag_eval.judge_model import current_ref
from rag_eval.text_safety import clean

LOG = logging.getLogger(__name__)
RAGAS_NAMES = ("faithfulness", "context_precision", "answer_relevancy")
JUDGE_NAMES = ("faithfulness", "completeness", "appropriate_uncertainty")
RUN_LIMIT = "RUN_LIMIT"
_SOURCES = re.compile(r"\s*\[sources:[0-9,\s]*\]\s*$", re.I)


@dataclass(frozen=True)
class Plan:
    """Each is "score", "zero" or "omit"."""

    faithfulness: str
    context_precision: str
    answer_relevancy: str


@dataclass(frozen=True)
class ScoreResult:
    scores: list[dict]
    unscored: list[dict]
    run_limit_reached: bool


def strip_sources(answer: str) -> str:
    return _SOURCES.sub("", answer)


def plan_for(is_answerable: bool, is_refusal: bool, has_passages: bool) -> Plan:
    if not is_answerable:
        return Plan("omit" if is_refusal else "score", "omit", "omit")
    precision = "score" if has_passages else "zero"
    if is_refusal:
        return Plan("omit", precision, "zero")
    return Plan("score", precision, "score")


async def score_answers(records, metrics, llm, concurrency: int) -> ScoreResult:
    slots = asyncio.Semaphore(concurrency)
    limit_reached = False

    async def score_one(record: AnswerRecord):
        nonlocal limit_reached
        if record.error:
            return record.id, None, record.error
        async with slots:
            if limit_reached:
                return record.id, None, RUN_LIMIT
            current_ref.set(record.id)  # each task has its own context
            try:
                scored = await _score(record, metrics, llm)
            except RunLimitReached:
                limit_reached = True
                return record.id, None, RUN_LIMIT
            except QuestionError as failure:
                return record.id, None, failure.code
        return record.id, scored, None

    scores, unscored = [], []
    for identifier, scored, reason in await asyncio.gather(*map(score_one, records)):
        LOG.info("scored ref=%s reason=%s", identifier, reason or "-")
        if reason:
            unscored.append({"id": identifier, "reason": reason})
        else:
            scores.append(scored)
    return ScoreResult(scores, unscored, limit_reached)


async def _score(record: AnswerRecord, metrics, llm) -> dict:
    answer = clean(strip_sources(record.answer))
    passages = [clean(passage) for passage in record.passages]
    plan = plan_for(record.is_answerable, record.is_refusal, bool(passages))
    reference = record.ground_truth_answer
    scored = {
        "id": record.id,
        "faithfulness": await _value(
            plan.faithfulness, lambda: metrics.faithfulness(record.question, answer, passages)
        ),
        "context_precision": await _value(
            plan.context_precision,
            lambda: metrics.context_precision(record.question, reference, passages),
        ),
        "answer_relevancy": await _value(
            plan.answer_relevancy, lambda: metrics.answer_relevancy(record.question, answer)
        ),
    }
    reply = await judge(llm, record.question, reference, answer, passages)
    scored["judge"] = reply.model_dump()
    return scored


async def _value(action: str, score) -> float | None:
    if action == "omit":
        return None
    if action == "zero":
        return 0.0
    value = await score()
    if not math.isfinite(value):
        raise QuestionError("NO_SCORE")
    return value


def build_metrics(run: dict, records, result: ScoreResult, config) -> dict:
    ragas = {name: _mean(s[name] for s in result.scores) for name in RAGAS_NAMES}
    totals = Totals(
        ragas["faithfulness"],
        ragas["context_precision"],
        len(result.unscored),
        len(records),
        result.run_limit_reached,
    )
    return {
        "run": run,
        "ragas": ragas,
        "judge": {name: _mean(s["judge"][name] for s in result.scores) for name in JUDGE_NAMES},
        "refusals": _refusals(records),
        "unscored": result.unscored,
        "gate": gate(totals, config.gate),
        "production_target": production_target(totals, config.production_target),
        "questions": result.scores,
    }


def _mean(values) -> float | None:
    present = [value for value in values if value is not None]
    return math.fsum(present) / len(present) if present else None


def _refusals(records) -> dict:
    asked = [record for record in records if not record.error]
    return {
        "correct": sum(not r.is_answerable and r.is_refusal for r in asked),
        "wrong": sum(r.is_answerable and r.is_refusal for r in asked),
        "missed": sum(not r.is_answerable and not r.is_refusal for r in asked),
    }
