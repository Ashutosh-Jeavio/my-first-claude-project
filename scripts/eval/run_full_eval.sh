#!/usr/bin/env bash
# Loads the test documents, starts the app, evaluates it and stops the app it started.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."
. scripts/tools/_common.sh
load_env

fail() {
  printf '%s\n' "$1" >&2
  exit 2
}

# Hides a generated value in GitHub Actions logs.
mask() {
  if [ "${GITHUB_ACTIONS:-}" = "true" ]; then
    printf '::add-mask::%s\n' "$1"
  fi
}

overlap="" label="" options=()
for arg in "$@"; do
  case "$arg" in
    --overlap=*) overlap="${arg#--overlap=}" ;;
    --label=*) label="${arg#--label=}" ;;
    --enforce-gate) options+=(--enforce-gate) ;;
    *) fail "Unknown argument: $arg" ;;
  esac
done
[[ -z "$overlap" || "$overlap" =~ ^[0-9]{1,3}$ ]] || fail "--overlap takes a whole number"
[[ -z "$label" || "$label" =~ ^[A-Za-z0-9_.-]{1,40}$ ]] || fail "--label takes letters, digits, . _ -"
if [ -n "$label" ]; then
  options+=(--label "$label")
fi

for name in VOYAGE_API_KEY GEMINI_API_KEY ANTHROPIC_API_KEY RAG_AUDIT_HMAC_KEY \
  PGVECTOR_URL PGVECTOR_USER PGVECTOR_PASSWORD; do
  [ -n "${!name:-}" ] || fail "Set $name"
done
if (exec 3<>/dev/tcp/127.0.0.1/8080) 2>/dev/null; then
  fail "Port 8080 is already in use"
fi

python="$(sidecar_python)"
mkdir -p target/eval/corpus
./mvnw -q -DskipTests package >&2
jar="$(find_jar)"

ingest=(java -jar "$jar" --spring.profiles.active=eval --rag.evaluation.mode=ingest-only)
if [ -n "$overlap" ]; then
  RAG_CHUNKING_OVERLAP="$overlap" "${ingest[@]}" >&2
else
  "${ingest[@]}" >&2
fi

# tr: Python on Windows ends the line with CRLF.
reader_password="$("$python" eval/sidecar/create_reader.py | tr -d '\r')"
key_lines="$(scripts/new_api_key.sh)"
api_key="$(sed -n 's/^key (shown once): *//p' <<<"$key_lines")"
key_hash="$(sed -n 's/^key-sha256: *//p' <<<"$key_lines")"
mask "$api_key"
mask "$reader_password"

app_pid=""
stop_app() {
  if [ -n "$app_pid" ]; then
    kill "$app_pid" 2>/dev/null || true
    wait "$app_pid" 2>/dev/null || true
  fi
}
trap stop_app EXIT
trap 'exit 130' INT TERM

RAG_CALLER_RAG_EVAL_KEY_SHA256="$key_hash" java -jar "$jar" --spring.profiles.active=eval-api >&2 &
app_pid=$!

ready=""
for _ in $(seq 1 120); do
  kill -0 "$app_pid" 2>/dev/null || fail "The app stopped while starting"
  status="$(curl -s -o /dev/null -w '%{http_code}' -X POST http://127.0.0.1:8080/api/query || true)"
  if [ "$status" = "401" ]; then
    ready=yes
    break
  fi
  sleep 1
done
[ -n "$ready" ] || fail "The app didn't answer within 120 seconds"

# A subshell, so the key and password are never on a command line.
(
  export RAG_EVAL_API_URL="http://127.0.0.1:8080" RAG_EVAL_API_KEY="$api_key"
  export RAG_EVAL_DB_URL="$PGVECTOR_URL" RAG_EVAL_DB_USER=rag_eval_reader
  export RAG_EVAL_DB_PASSWORD="$reader_password"
  unset PGVECTOR_PASSWORD GEMINI_API_KEY RAG_AUDIT_HMAC_KEY
  exec "$python" eval/sidecar/ragas_eval.py evaluate \
    --dataset src/test/resources/eval/eval-dataset.json ${options[@]+"${options[@]}"}
)
