"""Paths the sidecar may read: only those inside the repository."""

from pathlib import Path

from rag_eval.errors import InputError

REPO_ROOT = Path(__file__).resolve().parents[3]


def resolve_in_repo(path: str) -> Path:
    """Resolve against the repository, not the working directory."""
    try:
        resolved = (REPO_ROOT / path).resolve()
    except (OSError, ValueError) as error:
        raise InputError("That path can't be read") from error
    if not resolved.is_relative_to(REPO_ROOT):
        raise InputError("The path must be inside the repository")
    return resolved
