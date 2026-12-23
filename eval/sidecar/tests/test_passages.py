# tests/test_passages.py
import uuid

import pytest

from rag_eval.errors import QuestionError
from rag_eval.passages import fetch_passages

FIRST, SECOND = uuid.UUID(int=1), uuid.UUID(int=2)


class Stub:
    def __init__(self, audit, chunks):
        self.audit, self.chunks, self.calls = audit, chunks, []

    def run(self, sql, **params):
        self.calls.append((sql, params))
        return self.audit if "retrieval_audit_records" in sql else self.chunks


def injected(number, chunk):
    return {"number": number, "chunkId": str(chunk), "documentId": "d"}


def test_passages_follow_the_context_numbers_and_ids_are_bound():
    stub = Stub([[[injected(2, SECOND), injected(1, FIRST)]]], [[SECOND, "two"], [FIRST, "one"]])
    assert fetch_passages(stub, "req-1") == ["one", "two"]
    assert all("req-1" not in sql and str(FIRST) not in sql for sql, _ in stub.calls)


def test_no_context_gives_no_passages():
    assert fetch_passages(Stub([[[]]], []), "req-1") == []


@pytest.mark.parametrize("audit,chunks", [([], []), ([[[injected(1, FIRST)]]], [])])
def test_a_missing_row_or_chunk_is_an_error(audit, chunks):
    with pytest.raises(QuestionError) as raised:
        fetch_passages(Stub(audit, chunks), "req-1")
    assert raised.value.code == "PASSAGES_UNAVAILABLE"
