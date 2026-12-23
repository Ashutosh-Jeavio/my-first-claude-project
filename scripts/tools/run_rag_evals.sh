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
exec "$(sidecar_python)" eval/sidecar/ragas_eval.py evaluate --dataset "$dataset"
