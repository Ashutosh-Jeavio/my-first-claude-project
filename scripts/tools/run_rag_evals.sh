#!/usr/bin/env bash
# Evaluates a running app. stdout carries one JSON line; everything else goes to stderr.
set -euo pipefail
. "$(dirname "$0")/_common.sh"
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
load_env

dataset="src/test/resources/eval/eval-dataset.json"
for arg in "$@"; do
  case "$arg" in
    --dataset=*) dataset="${arg#--dataset=}" ;;
    *)
      printf '%s\n' '{"error":{"code":"BAD_INPUT","message":"The only argument is --dataset=<path>"}}'
      exit 2
      ;;
  esac
done

# The sidecar needs none of the app's own secrets.
unset PGVECTOR_PASSWORD GEMINI_API_KEY RAG_AUDIT_HMAC_KEY
# A missing package would otherwise end with no JSON line, or with 1, the code for a failed gate.
python="$(sidecar_python)" || python=""
if [ -z "$python" ] || ! PYTHONPATH=eval/sidecar "$python" -c 'import rag_eval.cli' >&2; then
  printf '%s\n' '{"error":{"code":"STARTUP_FAILED","message":"The evaluation sidecar is not installed. See Evaluation in CLAUDE.md. Details are on stderr."}}'
  exit 2
fi
exec "$python" eval/sidecar/ragas_eval.py evaluate --dataset "$dataset"
