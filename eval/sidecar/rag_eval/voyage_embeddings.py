"""Voyage embeddings for RAGAS's answer relevancy."""

import asyncio
import logging
import random
import time

import requests
from ragas.embeddings.base import BaseRagasEmbedding

from rag_eval.errors import CredentialsRejected, QuestionError

LOG = logging.getLogger(__name__)
URL = "https://api.voyageai.com/v1/embeddings"
MODEL = "voyage-3.5"
DIMENSIONS = 1024
TIMEOUT = (5, 30)
MAX_RETRIES = 3


class VoyageEmbeddings(BaseRagasEmbedding):
    def __init__(self, api_key, *, session=None, sleep=time.sleep, jitter=random.random):
        super().__init__()
        self._session = session or requests.Session()
        self._headers = {"Authorization": f"Bearer {api_key}"}
        self._sleep, self._jitter = sleep, jitter

    def embed_text(self, text, **kwargs):
        for attempt in range(MAX_RETRIES + 1):
            try:
                response = self._session.post(
                    URL,
                    # No input_type: a question is compared with a question.
                    json={"input": [text], "model": MODEL},
                    headers=self._headers,
                    timeout=TIMEOUT,
                    allow_redirects=False,
                )
            except requests.RequestException:  # a reply cut off midway included
                response = None
            if response is not None:
                if response.status_code == 200:
                    return _vector(response)
                if response.status_code in (401, 403):
                    raise CredentialsRejected("Voyage rejected the key")
                if response.status_code != 429 and response.status_code < 500:
                    break
            if attempt < MAX_RETRIES:
                status = "-" if response is None else response.status_code
                LOG.warning("voyage retry attempt=%d status=%s", attempt + 1, status)
                self._sleep(2**attempt + self._jitter())
        raise QuestionError("EMBEDDING_FAILED")

    async def aembed_text(self, text, **kwargs):
        return await asyncio.to_thread(self.embed_text, text)


def _vector(response) -> list[float]:
    try:
        vector = response.json()["data"][0]["embedding"]
    except (ValueError, KeyError, IndexError, TypeError) as error:
        raise QuestionError("EMBEDDING_FAILED") from error
    if not isinstance(vector, list) or len(vector) != DIMENSIONS:
        raise QuestionError("EMBEDDING_FAILED")
    return vector
