"""Says whether any changed path needs a RAG evaluation. CI runs this file by path."""

import sys

_JAVA = "src/main/java/com/capstone/rag/"
_PACKAGES = (
    "chunking",
    "retrieval",
    "contextbuilder",
    "generation",
    "query",
    "queryembedding",
    "embedding",
    "vectorstore",
    "evaluation",
)
_FOLDERS = (
    *(f"{_JAVA}{name}/" for name in _PACKAGES),
    "src/main/resources/prompts/",
    "eval/",
    "src/test/resources/eval/",
    "scripts/eval/",
)
_FILES = frozenset(
    {
        "src/main/resources/application.yml",
        "src/main/resources/application-eval.yml",
        "src/main/resources/application-eval-api.yml",
        "scripts/tools/run_rag_evals.sh",
        ".github/workflows/rag-evals.yml",
    }
)


def is_relevant(path: str) -> bool:
    return path in _FILES or path.startswith(_FOLDERS)


if __name__ == "__main__":
    print("true" if any(is_relevant(line.strip()) for line in sys.stdin) else "false")
