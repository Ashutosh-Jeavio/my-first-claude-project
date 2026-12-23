# tests/test_collect.py
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import pytest

from rag_eval.collect import AppClient, AppNotRunning, Pacing, collect
from rag_eval.dataset import DatasetEntry
from rag_eval.errors import CredentialsRejected, InputError, QuestionError


def ok(answer="35 credits. [Sources: 1]", sources=({"number": 1},)):
    return 200, {}, {"data": {"answer": answer, "sources": list(sources), "latencyMs": 5},
                     "meta": {"requestId": "00000000-0000-0000-0000-000000000001", "notices": []}}


CUT_OFF = "cut off"


@pytest.fixture
def app():
    replies, seen = [], []

    class Handler(BaseHTTPRequestHandler):
        def do_POST(self):
            body = self.rfile.read(int(self.headers["Content-Length"]))
            seen.append((self.path, self.headers["Authorization"], json.loads(body)))
            status, headers, payload = replies.pop(0)
            self.send_response(status)
            if payload == CUT_OFF:
                # Promises more than it sends, then closes: the connection drops mid-reply.
                self.send_header("Content-Length", "100")
                self.end_headers()
                self.wfile.write(b"{")
                return
            for name, value in headers.items():
                self.send_header(name, value)
            self.end_headers()
            self.wfile.write(json.dumps(payload).encode())

        def log_message(self, *args):
            pass

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    yield f"http://127.0.0.1:{server.server_port}", replies, seen
    server.shutdown()


def client(url, sleeps):
    pacing = Pacing(sleep=sleeps.append, jitter=lambda: 0.0, min_interval=0)
    return AppClient(url, "test-key", pacing=pacing)


def test_the_request_and_the_reply(app):
    url, replies, seen = app
    replies.append(ok())
    reply = client(url, []).ask("Meals?")
    assert seen == [("/api/query", "Bearer test-key", {"question": "Meals?"})]
    assert reply.has_sources and reply.latency_ms == 5


def test_a_reply_without_sources_is_a_refusal(app):
    url, replies, _ = app
    replies.append(ok("I don't have enough information to answer this.", ()))
    assert not client(url, []).ask("q").has_sources


def test_retry_after_is_honoured(app):
    url, replies, _ = app
    replies.extend([(429, {"Retry-After": "7"}, {}), ok()])
    sleeps = []
    client(url, sleeps).ask("q")
    assert sleeps == [7]


def test_502_is_retried_then_given_up(app):
    url, replies, _ = app
    replies.extend([(502, {}, {})] * 4)
    sleeps = []
    with pytest.raises(QuestionError) as raised:
        client(url, sleeps).ask("q")
    assert raised.value.code == "APP_UNAVAILABLE" and sleeps == [1, 2, 4]


def test_a_reply_cut_off_midway_is_retried(app):
    url, replies, _ = app
    replies.extend([(200, {}, CUT_OFF), ok()])
    assert client(url, []).ask("q").has_sources


def test_replies_that_keep_being_cut_off_fail_only_that_question(app):
    url, replies, _ = app
    replies.extend([(200, {}, CUT_OFF)] * 4)
    with pytest.raises(QuestionError) as raised:
        client(url, []).ask("q")
    assert raised.value.code == "APP_UNAVAILABLE"


def test_each_retry_is_logged_without_content(app, caplog):
    url, replies, _ = app
    replies.extend([(502, {}, {}), (200, {}, CUT_OFF), ok()])
    client(url, []).ask("secret-question")
    assert [(r.levelname, r.getMessage()) for r in caplog.records] == [
        ("WARNING", "app retry attempt=1 status=502"),
        ("WARNING", "app retry attempt=2 status=-"),
    ]


def test_401_stops_the_run(app):
    url, replies, _ = app
    replies.append((401, {}, {}))
    with pytest.raises(CredentialsRejected):
        client(url, []).ask("q")


def test_an_app_that_never_answered_is_not_running():
    with pytest.raises(AppNotRunning, match="isn't running"):
        client("http://127.0.0.1:1", []).ask("q")


def test_plain_http_is_for_this_machine_only():
    with pytest.raises(InputError):
        AppClient("http://rag.example.com", "test-key")


def test_each_question_is_saved_and_an_error_does_not_stop_the_run(app):
    url, replies, _ = app
    replies.extend([(422, {}, {}), ok()])
    entries = [DatasetEntry(id=i, question="q", ground_truth_answer="a", ground_truth_context="c",
                            source_document="d.pdf", is_answerable=True) for i in ("q01", "q02")]
    saved = []
    records = collect(entries, client(url, []), lambda _: ["p"], lambda r: saved.append(len(r)))
    assert [r.error for r in records] == ["HTTP_422", None]
    assert records[1].passages == ["p"] and not records[1].is_refusal
    assert saved == [1, 2]
