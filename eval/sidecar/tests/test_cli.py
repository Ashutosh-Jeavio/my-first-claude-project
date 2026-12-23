# tests/test_cli.py
import json
from datetime import datetime, timezone

import pytest

from rag_eval import cli
from rag_eval.collect import AnswerRecord
from rag_eval.judge import JudgeReply

ENV = {name: "fake-value" for name in (
    "ANTHROPIC_API_KEY", "VOYAGE_API_KEY", "RAG_EVAL_API_KEY", "RAG_EVAL_DB_URL",
    "RAG_EVAL_DB_USER", "RAG_EVAL_DB_PASSWORD")}


class Metrics:
    def __init__(self, faithfulness):
        self.value = faithfulness

    async def faithfulness(self, *args):
        return self.value

    async def context_precision(self, *args):
        return 1.0

    async def answer_relevancy(self, *args):
        return 1.0


class Llm:
    async def agenerate(self, *args, **kwargs):
        return JudgeReply(faithfulness=5, completeness=5, appropriate_uncertainty=5, reasoning="why")


def deps(tmp_path, faithfulness=1.0):
    def collect(entries, environ, save):
        records = [AnswerRecord(
            id=e.id, question=e.question, ground_truth_answer=e.ground_truth_answer,
            is_answerable=e.is_answerable, answer="private-answer [Sources: 1]", is_refusal=False,
            passages=["p"], request_id="r", latency_ms=1, error=None) for e in entries]
        save(records)
        return records

    return cli.Dependencies(collect, lambda environ, config: (Metrics(faithfulness), Llm()),
                            tmp_path, lambda: datetime(2030, 1, 1, tzinfo=timezone.utc))


@pytest.mark.parametrize("faithfulness,flags,code", [
    (1.0, ["--enforce-gate"], 0), (0.5, [], 0), (0.5, ["--enforce-gate"], 1),
    (float("nan"), [], 3)])
def test_exit_codes(tmp_path, faithfulness, flags, code):
    assert cli.main(["evaluate", *flags], ENV, deps(tmp_path, faithfulness)) == code


def test_dataset_alone_means_evaluate_and_stdout_is_one_line_without_reasoning(tmp_path, capsys, caplog):
    caplog.set_level("INFO")
    path = "src/test/resources/eval/eval-dataset.json"
    assert cli.main(["--dataset", path], ENV, deps(tmp_path)) == 0
    lines = capsys.readouterr().out.strip().splitlines()
    assert len(lines) == 1 and "reasoning" not in lines[0] and "private-answer" not in lines[0]
    folder = tmp_path / "20300101T000000Z"
    assert "why" in (folder / "metrics.json").read_text(encoding="utf-8")
    assert len(json.loads((folder / "answers.json").read_text(encoding="utf-8"))["answers"]) == 34
    for private in ("private-answer", "fake-value", "How much can I claim"):
        assert private not in caplog.text


def test_saved_answers_are_scored_without_asking_again(tmp_path, monkeypatch):
    cli.main(["evaluate"], ENV, deps(tmp_path))
    monkeypatch.setattr(cli, "resolve_in_repo", lambda path: tmp_path / path)
    again = deps(tmp_path)
    again.collect = None
    assert cli.main(["score", "--answers", "20300101T000000Z/answers.json"], ENV, again) == 0


def test_a_missing_variable_exits_2_with_a_json_error(tmp_path, capsys):
    env = {k: v for k, v in ENV.items() if k != "VOYAGE_API_KEY"}
    assert cli.main(["evaluate"], env, deps(tmp_path)) == 2
    error = json.loads(capsys.readouterr().out)["error"]
    assert error["code"] == "BAD_INPUT" and "VOYAGE_API_KEY" in error["message"]


def test_compare_needs_no_variables_and_prints_one_line(tmp_path, capsys, monkeypatch):
    cli.main(["evaluate"], ENV, deps(tmp_path))
    capsys.readouterr()
    monkeypatch.setattr(cli, "resolve_in_repo", lambda path: tmp_path / path)
    path = "20300101T000000Z/metrics.json"
    arguments = ["compare", "--baseline", path, "--baseline", path, "--candidate", path]
    assert cli.main(arguments, {}) == 0
    lines = capsys.readouterr().out.strip().splitlines()
    assert len(lines) == 1 and json.loads(lines[0])["worse"] is False
