# tests/test_ci.py
import pytest

from rag_eval.changes import is_relevant
from rag_eval.summary import render

JAVA = "src/main/java/com/capstone/rag/"


@pytest.mark.parametrize("path", [
    *[JAVA + name + "/X.java" for name in (
        "chunking", "retrieval", "contextbuilder", "generation", "query", "queryembedding",
        "embedding", "vectorstore", "evaluation")],
    "src/main/resources/prompts/answer-system.st", "src/main/resources/application.yml",
    "src/main/resources/application-eval.yml", "src/main/resources/application-eval-api.yml",
    "eval/sidecar/ragas_eval.py", "src/test/resources/eval/eval-dataset.json",
    "scripts/eval/run_full_eval.sh", "scripts/tools/run_rag_evals.sh", ".github/workflows/rag-evals.yml"])
def test_relevant(path):
    assert is_relevant(path)


@pytest.mark.parametrize("path", [
    JAVA + "web/X.java", "docs/evaluation/rag-diagnosis.md", "CLAUDE.md", "scripts/new_api_key.sh"])
def test_not_relevant(path):
    assert not is_relevant(path)


def test_the_summary_shows_scores_gate_and_a_target_warning():
    text = render({"ragas": {"faithfulness": 0.82, "context_precision": 0.72, "answer_relevancy": 0.9},
                   "judge": {"faithfulness": 4.0, "completeness": 4.0, "appropriate_uncertainty": 4.0},
                   "refusals": {"correct": 5, "wrong": 0, "missed": 0}, "unscored": [],
                   "gate": {"status": "passed", "failures": []}, "production_target": {"met": False}})
    assert "passed" in text and "0.8200" in text and "production target" in text


def test_a_run_without_scores_says_so():
    assert "No scores" in render(None)
