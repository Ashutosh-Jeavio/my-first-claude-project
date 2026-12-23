"""The text of the passages the app put into one answer's context."""

from rag_eval.errors import QuestionError

_AUDIT = "SELECT injected FROM retrieval_audit_records WHERE request_id = CAST(:request_id AS uuid)"
_CHUNKS = "SELECT id, content FROM document_chunks WHERE id = ANY(CAST(:ids AS uuid[]))"


def fetch_passages(connection, request_id: str) -> list[str]:
    """In context order."""
    try:
        rows = connection.run(_AUDIT, request_id=request_id)
        if not rows:
            raise QuestionError("PASSAGES_UNAVAILABLE")
        injected = sorted(rows[0][0], key=lambda item: item["number"])
        if not injected:
            return []
        ids = [item["chunkId"] for item in injected]
        texts = {str(row[0]): row[1] for row in connection.run(_CHUNKS, ids=ids)}
        return [texts[str(chunk_id)] for chunk_id in ids]
    except QuestionError:
        raise
    except Exception as error:  # a pg8000 error, or a row that isn't the shape expected
        raise QuestionError("PASSAGES_UNAVAILABLE") from error
