"""The command line: evaluate, score and compare."""

import argparse
import asyncio
import json
import logging
import os
import subprocess
import sys
from collections.abc import Callable
from dataclasses import dataclass
from datetime import datetime, timezone
from functools import partial
from importlib.metadata import version
from pathlib import Path

from anthropic import AsyncAnthropic

from rag_eval.collect import AnswerRecord, AppClient, collect
from rag_eval.compare import compare
from rag_eval.dataset import DEFAULT_DATASET, load_dataset
from rag_eval.db import connect
from rag_eval.errors import CredentialsRejected, InputError
from rag_eval.judge_model import JudgeModel, load_system_prompt
from rag_eval.passages import fetch_passages
from rag_eval.paths import REPO_ROOT, resolve_in_repo
from rag_eval.ragas_metrics import RagasMetrics
from rag_eval.scoring import build_metrics, score_answers
from rag_eval.settings import load_config, require_env
from rag_eval.voyage_embeddings import VoyageEmbeddings

LOG = logging.getLogger(__name__)
COMMANDS = ("evaluate", "score", "compare")
SCORING_VARIABLES = ("ANTHROPIC_API_KEY", "VOYAGE_API_KEY")
COLLECT_VARIABLES = (
    "RAG_EVAL_API_KEY",
    "RAG_EVAL_DB_URL",
    "RAG_EVAL_DB_USER",
    "RAG_EVAL_DB_PASSWORD",
)
DEFAULT_API_URL = "http://localhost:8080"
NOISY_LOGGERS = ("anthropic", "httpx2", "urllib3", "ragas", "instructor", "langchain")
EXIT_DONE, EXIT_GATE_FAILED, EXIT_BAD_INPUT, EXIT_INCOMPLETE = 0, 1, 2, 3


@dataclass
class Dependencies:
    collect: Callable
    scorers: Callable
    output_root: Path
    now: Callable[[], datetime]


class _Parser(argparse.ArgumentParser):
    def error(self, message):
        raise InputError(message)


def main(argv=None, environ=None, deps=None) -> int:
    argv = list(sys.argv[1:] if argv is None else argv)
    if not argv or argv[0] not in (*COMMANDS, "-h", "--help"):
        argv.insert(0, "evaluate")
    _set_up_logging()
    try:
        args = _parser().parse_args(argv)
        if args.command == "compare":
            return _compare(args)
        environ = os.environ if environ is None else environ
        return _run(args, environ, deps or default_dependencies())
    except InputError as error:
        return _fail("BAD_INPUT", str(error))
    except CredentialsRejected as error:
        return _fail("CREDENTIALS_REJECTED", str(error))
    except Exception as error:  # the class only: a message could hold evaluated text
        LOG.error("run failed error=%s", type(error).__name__)
        return _fail("INTERNAL_ERROR", "The evaluation stopped unexpectedly")


def _parser() -> argparse.ArgumentParser:
    parser = _Parser(prog="ragas_eval.py", description="Evaluate the RAG system.")
    commands = parser.add_subparsers(dest="command", required=True)
    evaluate = commands.add_parser("evaluate", help="ask the questions, then score the answers")
    evaluate.add_argument("--dataset", default=DEFAULT_DATASET)
    evaluate.add_argument("--label", default="")
    evaluate.add_argument("--enforce-gate", action="store_true")
    score = commands.add_parser("score", help="score a saved answers.json")
    score.add_argument("--answers", required=True)
    score.add_argument("--enforce-gate", action="store_true")
    comparison = commands.add_parser("compare", help="compare a run with two baselines")
    comparison.add_argument("--baseline", action="append", required=True)
    comparison.add_argument("--candidate", required=True)
    return parser


def _run(args, environ, deps) -> int:
    config = load_config()
    names = SCORING_VARIABLES + (COLLECT_VARIABLES if args.command == "evaluate" else ())
    require_env(environ, *names)  # before any paid call
    started = deps.now().astimezone(timezone.utc)
    if args.command == "score":
        run, records = _saved(args.answers)
        folder = _folder(deps.output_root, started)
    else:
        entries = load_dataset(resolve_in_repo(args.dataset))
        run = {
            "label": args.label,
            "started_at": started.strftime("%Y-%m-%dT%H:%M:%SZ"),
            "commit": _commit(),
            "dataset_size": len(entries),
        }
        folder = _folder(deps.output_root, started)
        records = deps.collect(entries, environ, partial(_save_answers, folder, run))
    metrics = _score(run, records, deps.scorers(environ, config), config)
    _write(folder / "metrics.json", metrics)
    _print(_without_reasoning(metrics))
    return _exit_code(metrics, args.enforce_gate)


def _score(run, records, scorers, config) -> dict:
    ragas_metrics, llm = scorers
    result = asyncio.run(
        score_answers(records, ragas_metrics, llm, config.scoring.concurrency)
    )
    run = run | {
        "judge_model": config.judge.model,
        "effort": config.judge.effort,
        "ragas_version": version("ragas"),
    }
    return build_metrics(run, records, result, config)


def _exit_code(metrics: dict, enforce_gate: bool) -> int:
    if not metrics["production_target"]["met"]:
        LOG.warning("The production target is not met")
    status = metrics["gate"]["status"]
    if status == "incomplete":
        return EXIT_INCOMPLETE
    return EXIT_GATE_FAILED if status == "failed" and enforce_gate else EXIT_DONE


def _compare(args) -> int:
    baselines = [_read_json(path) for path in args.baseline]
    _print(compare(baselines, _read_json(args.candidate)))
    return EXIT_DONE


def _read_json(path: str):
    try:
        return json.loads(resolve_in_repo(path).read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise InputError("A file can't be read as JSON") from error


def _saved(path: str) -> tuple[dict, list[AnswerRecord]]:
    saved = _read_json(path)
    try:
        return saved["run"], [AnswerRecord.model_validate(item) for item in saved["answers"]]
    except (KeyError, TypeError, ValueError):
        raise InputError("That isn't a saved answers.json") from None


def _folder(root: Path, started: datetime) -> Path:
    folder = root / started.strftime("%Y%m%dT%H%M%SZ")
    folder.mkdir(parents=True, exist_ok=True)
    return folder


def _save_answers(folder: Path, run: dict, records: list[AnswerRecord]) -> None:
    _write(folder / "answers.json", {"run": run, "answers": [r.model_dump() for r in records]})


def _write(path: Path, content: dict) -> None:
    # Replaced in one step, so a stopped run never leaves half a file.
    partial_file = path.with_suffix(".tmp")
    partial_file.write_text(json.dumps(content, indent=2), encoding="utf-8")
    partial_file.replace(path)


def _without_reasoning(metrics: dict) -> dict:
    questions = [
        question
        | {"judge": {k: v for k, v in question["judge"].items() if k != "reasoning"}}
        for question in metrics["questions"]
    ]
    return metrics | {"questions": questions}


def _print(content: dict) -> None:
    print(json.dumps(content, ensure_ascii=True, separators=(",", ":")))


def _fail(code: str, message: str) -> int:
    _print({"error": {"code": code, "message": message}})
    return EXIT_BAD_INPUT


def _commit() -> str:
    try:
        return subprocess.run(
            ["git", "rev-parse", "HEAD"], cwd=REPO_ROOT, capture_output=True, text=True, check=True
        ).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        return "unknown"


def _set_up_logging() -> None:
    logging.basicConfig(stream=sys.stderr, level=logging.INFO, format="%(levelname)s %(message)s")
    for name in NOISY_LOGGERS:  # their messages can carry request bodies
        logging.getLogger(name).setLevel(logging.CRITICAL)


def default_dependencies() -> Dependencies:
    return Dependencies(
        _collect_from_app,
        _scorers,
        REPO_ROOT / "target" / "eval",
        lambda: datetime.now(timezone.utc),
    )


def _collect_from_app(entries, environ, save) -> list[AnswerRecord]:
    client = AppClient(
        environ.get("RAG_EVAL_API_URL", "").strip() or DEFAULT_API_URL,
        environ["RAG_EVAL_API_KEY"].strip(),
    )
    connection = connect(
        environ["RAG_EVAL_DB_URL"].strip(),
        environ["RAG_EVAL_DB_USER"].strip(),
        environ["RAG_EVAL_DB_PASSWORD"].strip(),
    )
    try:
        return collect(entries, client, partial(fetch_passages, connection), save)
    finally:
        connection.close()


def _scorers(environ, config) -> tuple[RagasMetrics, JudgeModel]:
    llm = JudgeModel(
        AsyncAnthropic(api_key=environ["ANTHROPIC_API_KEY"].strip()),
        model=config.judge.model,
        effort=config.judge.effort,
        limits=config.limits,
        system_prompt=load_system_prompt(),
    )
    embeddings = VoyageEmbeddings(environ["VOYAGE_API_KEY"].strip())
    return RagasMetrics(llm, embeddings), llm
