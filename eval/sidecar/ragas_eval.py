"""Entry point: python ragas_eval.py evaluate | score | compare."""

import sys

from rag_eval import cli

if __name__ == "__main__":
    sys.exit(cli.main())
