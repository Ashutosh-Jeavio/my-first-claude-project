"""Markdown for the CI job summary. CI runs this file by path."""

import json
import sys
from pathlib import Path


def render(metrics: dict | None) -> str:
    if not metrics:
        return "## RAG evaluation\n\nNo scores: the run stopped before it could write them.\n"
    gate = metrics.get("gate", {})
    lines = ["## RAG evaluation", "", f"Gate: **{gate.get('status', 'unknown')}**", ""]
    lines += [f"- {failure}" for failure in gate.get("failures", [])]
    if not metrics.get("production_target", {}).get("met", False):
        lines += ["", "Warning: the production target is not met."]
    lines += ["", "| Score | Value |", "|---|---|"]
    for group in ("ragas", "judge"):
        for name, value in metrics.get(group, {}).items():
            shown = "-" if value is None else f"{value:.4f}"
            lines.append(f"| {group} {name} | {shown} |")
    refusals = metrics.get("refusals", {})
    counts = ", ".join(f"{name} {count}" for name, count in refusals.items())
    lines += ["", f"Refusals: {counts or '-'}"]
    unscored = metrics.get("unscored", [])
    listed = ", ".join(f"{item['id']} ({item['reason']})" for item in unscored)
    lines += ["", f"Unscored: {listed or 'none'}"]
    return "\n".join(lines) + "\n"


def _newest(folder: Path) -> dict | None:
    """Folder names are timestamps, so the last one is the newest."""
    files = sorted(folder.glob("*/metrics.json"))
    if not files:
        return None
    return json.loads(files[-1].read_text(encoding="utf-8"))


if __name__ == "__main__":
    print(render(_newest(Path(sys.argv[1]))))
