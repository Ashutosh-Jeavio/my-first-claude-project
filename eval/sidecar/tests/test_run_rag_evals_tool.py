"""scripts/tools/run_rag_evals.sh, run from a copy so that no real .env is ever loaded."""

import json
import os
import shutil
import subprocess
from pathlib import Path

import pytest

TOOLS = Path(__file__).resolve().parents[3] / "scripts" / "tools"


def bash() -> str:
    if os.name != "nt":
        return "bash"
    # A bare "bash" on Windows can be WSL's, so take the one that ships with Git.
    git = Path(shutil.which("git"))
    return str(next(p / "bin" / "bash.exe" for p in git.parents if (p / "bin" / "bash.exe").is_file()))


def run_tool(tmp_path, fake_python):
    """The tool with a stand-in for the sidecar environment's Python."""
    tools = tmp_path / "scripts" / "tools"
    tools.mkdir(parents=True)
    for name in ("_common.sh", "run_rag_evals.sh"):
        shutil.copy(TOOLS / name, tools / name)
    python = tmp_path / "eval" / "sidecar" / ".venv" / "bin" / "python"
    python.parent.mkdir(parents=True)
    python.write_text("#!/usr/bin/env bash\n" + fake_python, encoding="utf-8", newline="\n")
    python.chmod(0o755)
    return subprocess.run(
        [bash(), "scripts/tools/run_rag_evals.sh"], cwd=tmp_path, capture_output=True, text=True
    )


@pytest.mark.parametrize("failure", ["exit 1", "exit 49"])
def test_a_python_without_the_sidecar_packages_gives_one_json_error_line(tmp_path, failure):
    result = run_tool(tmp_path, f"echo 'No module named ragas' >&2\n{failure}\n")

    assert result.returncode == 2
    assert len(result.stdout.splitlines()) == 1
    assert json.loads(result.stdout)["error"]["code"] == "STARTUP_FAILED"
    assert "No module named ragas" in result.stderr


def test_an_installed_sidecar_is_run_and_keeps_its_exit_code(tmp_path):
    result = run_tool(tmp_path, 'if [ "$1" = "-c" ]; then exit 0; fi\necho "$@"\nexit 3\n')

    assert result.returncode == 3
    assert result.stdout.splitlines() == [
        "eval/sidecar/ragas_eval.py evaluate --dataset src/test/resources/eval/eval-dataset.json"
    ]
