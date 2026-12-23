"""RAGAS's faithfulness, context precision and answer relevancy."""

import math

from ragas.metrics.collections import AnswerRelevancy, ContextPrecision, Faithfulness

from rag_eval.errors import QuestionError


class RagasMetrics:
    def __init__(self, llm, embeddings):
        self._faithfulness = Faithfulness(llm=llm)
        self._context_precision = ContextPrecision(llm=llm)
        self._answer_relevancy = AnswerRelevancy(llm=llm, embeddings=embeddings)

    async def faithfulness(self, question: str, answer: str, passages: list[str]) -> float:
        return await _number(
            self._faithfulness.ascore(
                user_input=question, response=answer, retrieved_contexts=passages
            )
        )

    async def context_precision(self, question: str, reference: str, passages: list[str]) -> float:
        return await _number(
            self._context_precision.ascore(
                user_input=question, reference=reference, retrieved_contexts=passages
            )
        )

    async def answer_relevancy(self, question: str, answer: str) -> float:
        return await _number(self._answer_relevancy.ascore(user_input=question, response=answer))


async def _number(scoring) -> float:
    try:
        value = (await scoring).value
    except ValueError as error:  # RAGAS refuses an empty answer or no passages
        raise QuestionError("NO_SCORE") from error
    if not isinstance(value, (int, float)) or not math.isfinite(value):
        raise QuestionError("NO_SCORE")
    return float(value)
