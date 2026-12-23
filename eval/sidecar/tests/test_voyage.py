# tests/test_voyage.py
from types import SimpleNamespace

import pytest
import requests

from rag_eval.errors import CredentialsRejected, QuestionError
from rag_eval.voyage_embeddings import VoyageEmbeddings


def response(status, vector=None):
    return SimpleNamespace(status_code=status, headers={},
                           json=lambda: {"data": [{"embedding": vector or [0.5] * 1024}]})


class Session:
    def __init__(self, *responses):
        self.responses, self.calls = list(responses), []

    def post(self, url, **kwargs):
        self.calls.append((url, kwargs))
        next_response = self.responses.pop(0)
        if isinstance(next_response, Exception):
            raise next_response
        return next_response


def embed(session):
    return VoyageEmbeddings("test-key", session=session, sleep=lambda _: None).embed_text("q")


def test_the_request_has_no_input_type():
    session = Session(response(200))
    assert len(embed(session)) == 1024
    url, sent = session.calls[0]
    assert url == "https://api.voyageai.com/v1/embeddings"
    assert sent["json"] == {"input": ["q"], "model": "voyage-3.5"}
    assert sent["headers"] == {"Authorization": "Bearer test-key"}


def test_a_transient_error_is_retried():
    assert embed(Session(response(503), response(200)))


def test_a_reply_cut_off_midway_is_retried():
    cut = requests.exceptions.ChunkedEncodingError()
    assert embed(Session(cut, response(200)))


def test_replies_that_keep_being_cut_off_fail_only_that_question():
    with pytest.raises(QuestionError) as raised:
        embed(Session(*[requests.exceptions.ChunkedEncodingError()] * 4))
    assert raised.value.code == "EMBEDDING_FAILED"


@pytest.mark.parametrize("session", [Session(*[response(503)] * 4), Session(response(200, [0.1]))])
def test_a_lasting_error_or_wrong_size_fails_the_question(session):
    with pytest.raises(QuestionError) as raised:
        embed(session)
    assert raised.value.code == "EMBEDDING_FAILED"


def test_a_rejected_key_stops_the_run():
    with pytest.raises(CredentialsRejected):
        embed(Session(response(401)))
