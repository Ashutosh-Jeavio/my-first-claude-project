"""Asks each question once through POST /api/query."""

import logging
import random
import time
from collections.abc import Callable
from dataclasses import dataclass
from urllib.parse import urlsplit

import requests
from pydantic import BaseModel, ConfigDict

from rag_eval.dataset import DatasetEntry
from rag_eval.db import LOOPBACK_HOSTS
from rag_eval.errors import CredentialsRejected, InputError, QuestionError

LOG = logging.getLogger(__name__)
TIMEOUT = (5, 60)
MAX_RETRIES = 3
MAX_RETRY_AFTER_SECONDS = 60


class AppNotRunning(InputError):
    pass


@dataclass(frozen=True)
class Reply:
    answer: str
    has_sources: bool
    request_id: str
    latency_ms: int


class AnswerRecord(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: str
    question: str
    ground_truth_answer: str
    is_answerable: bool
    answer: str | None
    is_refusal: bool
    passages: list[str]
    request_id: str | None
    latency_ms: int | None
    error: str | None


@dataclass(frozen=True)
class Pacing:
    """How the client waits between requests."""

    sleep: Callable[[float], None] = time.sleep
    jitter: Callable[[], float] = random.random
    min_interval: float = 2.0


class AppClient:
    def __init__(self, base_url, api_key, *, session=None, pacing=Pacing()):
        self._base_url = base_url.rstrip("/")
        self._session = session or requests.Session()
        self._headers = {"Authorization": f"Bearer {api_key}"}
        self._pacing = pacing
        self._answered, self._last_sent = False, None
        parts = urlsplit(self._base_url)
        if parts.username or parts.password:
            raise InputError("The app URL must not carry credentials")
        loopback = parts.hostname in LOOPBACK_HOSTS
        if parts.scheme != "https" and not (parts.scheme == "http" and loopback):
            raise InputError("The app URL must be https, or http on this machine")
        if loopback:
            self._session.trust_env = False  # never send this machine's traffic to a proxy

    def ask(self, question: str) -> Reply:
        retries = 0
        while True:
            response = self._post(question)
            status = None if response is None else response.status_code
            if status == 200:
                return _reply(response)
            if status == 401:
                raise CredentialsRejected("The app rejected the access key")
            if status not in (None, 429, 502):
                raise QuestionError(f"HTTP_{status}")
            if retries == MAX_RETRIES:
                if not self._answered:
                    raise AppNotRunning(f"The app isn't running at {self._base_url}")
                raise QuestionError("RATE_LIMITED" if status == 429 else "APP_UNAVAILABLE")
            LOG.warning("app retry attempt=%d status=%s", retries + 1, status or "-")
            self._pacing.sleep(self._delay(response, retries))
            retries += 1

    def _post(self, question):
        self._pace()
        try:
            response = self._session.post(
                f"{self._base_url}/api/query",
                json={"question": question},
                headers=self._headers,
                timeout=TIMEOUT,
                allow_redirects=False,
            )
        except requests.RequestException as error:
            # A reply cut off midway still shows that the app is running.
            if isinstance(error, requests.exceptions.ChunkedEncodingError):
                self._answered = True
            return None
        self._answered = True
        return response

    def _pace(self):
        if self._last_sent is not None:
            wait = self._pacing.min_interval - (time.monotonic() - self._last_sent)
            if wait > 0:
                self._pacing.sleep(wait)
        self._last_sent = time.monotonic()

    def _delay(self, response, retries):
        backoff = 2**retries
        if response is None or response.status_code != 429:
            return backoff + self._pacing.jitter()
        try:
            seconds = int(response.headers.get("Retry-After", ""))
        except ValueError:
            return backoff + self._pacing.jitter()
        return min(max(seconds, 0), MAX_RETRY_AFTER_SECONDS)


def _reply(response) -> Reply:
    try:
        body = response.json()
        data, request_id = body["data"], body["meta"]["requestId"]
        answer, sources, latency = data["answer"], data["sources"], data["latencyMs"]
    except (ValueError, KeyError, TypeError) as error:
        raise QuestionError("BAD_REPLY") from error
    if not (
        isinstance(answer, str)
        and isinstance(sources, list)
        and isinstance(request_id, str)
        and isinstance(latency, int)
    ):
        raise QuestionError("BAD_REPLY")
    return Reply(answer, bool(sources), request_id, latency)


def collect(
    entries: list[DatasetEntry],
    client: AppClient,
    passages_for: Callable[[str], list[str]],
    save: Callable[[list[AnswerRecord]], None],
) -> list[AnswerRecord]:
    records = []
    for entry in entries:
        records.append(_record(entry, client, passages_for))
        save(records)
    return records


def _record(entry, client, passages_for) -> AnswerRecord:
    reply, passages, error = None, [], None
    try:
        reply = client.ask(entry.question)
        passages = passages_for(reply.request_id)
    except QuestionError as failure:
        error = failure.code
    LOG.info("collected ref=%s error=%s", entry.id, error)
    return AnswerRecord(
        id=entry.id,
        question=entry.question,
        ground_truth_answer=entry.ground_truth_answer,
        is_answerable=entry.is_answerable,
        answer=reply.answer if reply else None,
        is_refusal=bool(reply) and not reply.has_sources,
        passages=passages,
        request_id=reply.request_id if reply else None,
        latency_ms=reply.latency_ms if reply else None,
        error=error,
    )
