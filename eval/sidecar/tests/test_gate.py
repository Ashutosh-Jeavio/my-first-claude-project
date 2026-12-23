# tests/test_gate.py
import pytest

from rag_eval.errors import InputError
from rag_eval.gate import Totals, gate, production_target
from rag_eval.settings import load_config, require_env

CONFIG = load_config()


def test_the_committed_settings():
    assert (CONFIG.judge.model, CONFIG.judge.effort) == ("claude-sonnet-5-6", "medium")
    assert (CONFIG.gate.faithfulness_min, CONFIG.gate.context_precision_min) == (0.80, 0.70)
    assert (CONFIG.production_target.faithfulness_min,
            CONFIG.production_target.context_precision_min) == (0.85, 0.75)
    assert (CONFIG.limits.max_request_chars, CONFIG.limits.max_reply_tokens,
            CONFIG.limits.max_requests_per_run) == (60000, 8000, 1000)
    assert (CONFIG.gate.unscored_max_ratio, CONFIG.scoring.concurrency) == (0.05, 4)


@pytest.mark.parametrize("faithfulness,precision,unscored,status", [
    (0.80, 0.70, 0, "passed"),
    (0.7999, 0.90, 0, "failed"),
    (0.90, 0.6999, 0, "failed"),
    (0.90, 0.90, 1, "passed"),
    (0.90, 0.90, 2, "incomplete"),
    (0.10, 0.10, 2, "incomplete"),
    (None, 0.90, 0, "incomplete"),
    (0.90, None, 0, "incomplete"),
])
def test_gate(faithfulness, precision, unscored, status):
    assert gate(Totals(faithfulness, precision, unscored, 34), CONFIG.gate)["status"] == status


def test_reaching_the_request_limit_is_incomplete():
    totals = Totals(0.9, 0.9, 0, 34, run_limit_reached=True)
    assert gate(totals, CONFIG.gate)["status"] == "incomplete"


def test_the_production_target_only_warns():
    totals = Totals(0.82, 0.72, 0, 34)
    assert gate(totals, CONFIG.gate)["status"] == "passed"
    assert production_target(totals, CONFIG.production_target)["met"] is False


def test_a_missing_variable_is_named_and_no_value_shown():
    with pytest.raises(InputError, match="VOYAGE_API_KEY") as raised:
        require_env({"ANTHROPIC_API_KEY": "fake-value", "VOYAGE_API_KEY": " "},
                    "ANTHROPIC_API_KEY", "VOYAGE_API_KEY")
    assert "fake-value" not in str(raised.value)
