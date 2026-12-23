"""The evaluation dataset: 20 to 50 questions with their reference answers."""

import json
from pathlib import Path

from pydantic import BaseModel, ConfigDict, Field, ValidationError, model_validator

from rag_eval.errors import InputError

DEFAULT_DATASET = "src/test/resources/eval/eval-dataset.json"
IDK_ANSWER = "I don't have enough information to answer this."
MIN_ENTRIES, MAX_ENTRIES = 20, 50


class DatasetEntry(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)

    id: str = Field(min_length=1)
    question: str = Field(min_length=1)
    ground_truth_answer: str = Field(min_length=1)
    ground_truth_context: str
    source_document: str | None
    is_answerable: bool

    @model_validator(mode="after")
    def _support_matches_answerability(self):
        if self.is_answerable:
            if not self.ground_truth_context.strip() or not (self.source_document or "").strip():
                raise ValueError("an answerable entry needs a context and a source document")
        elif (
            self.ground_truth_answer != IDK_ANSWER
            or self.ground_truth_context != ""
            or self.source_document is not None
        ):
            raise ValueError("an unanswerable entry has the fixed answer and no support")
        return self


def load_dataset(path: Path) -> list[DatasetEntry]:
    try:
        raw = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise InputError("The dataset isn't a readable JSON file") from error
    if not isinstance(raw, list) or not MIN_ENTRIES <= len(raw) <= MAX_ENTRIES:
        raise InputError(f"The dataset must hold {MIN_ENTRIES} to {MAX_ENTRIES} entries")
    entries, seen = [], set()
    for position, item in enumerate(raw, start=1):
        entry = _entry(position, item)
        if entry.id in seen:
            raise InputError(f"Entry {entry.id}: the id is used twice")
        seen.add(entry.id)
        entries.append(entry)
    return entries


def _entry(position: int, item) -> DatasetEntry:
    try:
        return DatasetEntry.model_validate(item)
    except ValidationError as error:
        # Names the entry and field, never a value.
        identifier = item.get("id") if isinstance(item, dict) else None
        name = identifier if isinstance(identifier, str) and identifier else f"number {position}"
        first = error.errors()[0]
        field = ".".join(str(part) for part in first["loc"]) or first["msg"]
        raise InputError(f"Entry {name}: {field}") from None
