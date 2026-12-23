# tests/test_dataset.py
import json

import pytest

from rag_eval.dataset import DEFAULT_DATASET, IDK_ANSWER, load_dataset
from rag_eval.errors import InputError
from rag_eval.paths import REPO_ROOT, resolve_in_repo


def entry(number, **changes):
    base = {"id": f"q{number:02d}", "question": "Q?", "ground_truth_answer": "A.",
            "ground_truth_context": "C.", "source_document": "d.pdf", "is_answerable": True}
    return base | changes


def load(tmp_path, entries):
    path = tmp_path / "data.json"
    path.write_text(json.dumps(entries), encoding="utf-8")
    return load_dataset(path)


def test_the_committed_file_has_34_entries_with_5_unanswerable():
    entries = load_dataset(resolve_in_repo(DEFAULT_DATASET))
    assert len(entries) == 34
    assert sum(not e.is_answerable for e in entries) == 5


@pytest.mark.parametrize("count", [19, 51])
def test_a_dataset_outside_20_to_50_is_refused(tmp_path, count):
    with pytest.raises(InputError):
        load(tmp_path, [entry(n) for n in range(count)])


@pytest.mark.parametrize("bad", [
    {"extra": 1},
    {"question": ""},
    {"is_answerable": "yes"},
    {"id": "q00"},  # duplicate
    {"is_answerable": False, "ground_truth_answer": IDK_ANSWER, "source_document": None},  # keeps a context
    {"ground_truth_context": ""},  # answerable without support
])
def test_a_bad_entry_is_refused_and_named(tmp_path, bad):
    entries = [entry(n) for n in range(19)] + [entry(19, **bad)]
    with pytest.raises(InputError, match=entries[19]["id"]):
        load(tmp_path, entries)


def test_a_missing_field_is_refused(tmp_path):
    broken = entry(19)
    del broken["question"]
    with pytest.raises(InputError, match="question"):
        load(tmp_path, [entry(n) for n in range(19)] + [broken])


@pytest.mark.parametrize("path", ["../outside.json", "/etc/passwd", "eval/../../outside.json"])
def test_a_path_outside_the_repo_is_refused(path):
    with pytest.raises(InputError):
        resolve_in_repo(path)


def test_a_relative_path_resolves_against_the_repo():
    assert resolve_in_repo("eval/questions.json") == REPO_ROOT / "eval" / "questions.json"
