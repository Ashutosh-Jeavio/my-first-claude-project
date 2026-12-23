"""The RAG evaluation sidecar."""

import os

# Set before any RAGAS, LangChain or Anthropic import.
os.environ["RAGAS_DO_NOT_TRACK"] = "true"
os.environ["LANGSMITH_TRACING"] = "false"
os.environ["LANGCHAIN_TRACING_V2"] = "false"
os.environ.pop("ANTHROPIC_LOG", None)  # debug logging would write request bodies
