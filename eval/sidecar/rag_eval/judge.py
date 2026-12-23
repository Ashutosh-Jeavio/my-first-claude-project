"""The 1-5 judge."""

from pathlib import Path

from pydantic import BaseModel, ConfigDict, Field

from rag_eval.text_safety import clean, escape_delimiters

INSTRUCTIONS_PATH = Path(__file__).resolve().parents[1] / "prompts" / "judge-system.txt"


class JudgeReply(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True, str_strip_whitespace=True)

    faithfulness: int = Field(ge=1, le=5)
    completeness: int = Field(ge=1, le=5)
    appropriate_uncertainty: int = Field(ge=1, le=5)
    reasoning: str = Field(min_length=1)


def judge_prompt(question: str, reference: str, answer: str, passages: list[str]) -> str:
    """Each value goes in its own tagged block, unable to close it."""
    numbered = "\n".join(
        f'<passage n="{number}">{_safe(text)}</passage>'
        for number, text in enumerate(passages, start=1)
    )
    return (
        f"<question>{_safe(question)}</question>\n"
        f"<reference_answer>{_safe(reference)}</reference_answer>\n"
        f"<answer>{_safe(answer)}</answer>\n"
        f"<passages>\n{numbered}\n</passages>"
    )


async def judge(llm, question, reference, answer, passages) -> JudgeReply:
    return await llm.agenerate(
        judge_prompt(question, reference, answer, passages),
        JudgeReply,
        instructions=INSTRUCTIONS_PATH.read_text(encoding="utf-8").strip(),
    )


def _safe(value: str) -> str:
    return escape_delimiters(clean(value))
