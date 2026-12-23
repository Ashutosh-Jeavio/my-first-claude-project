#!/usr/bin/env bash
# Shared by the tool scripts. stdout carries one JSON line; everything else goes to stderr.

run_tool() {
  local name="$1"
  shift
  cd "$(dirname "${BASH_SOURCE[0]}")/../.."

  load_env

  local jar
  jar="$(find_jar)"
  if [ -z "$jar" ]; then
    ./mvnw -q -DskipTests package >&2 || startup_failed 1
    jar="$(find_jar)"
  fi

  # On Windows, Java replaces non-ASCII argument characters with "?", so the query goes as base64.
  local args=() arg
  for arg in "$@"; do
    if [[ "$arg" == --query=* ]]; then
      arg="--query-base64=$(printf '%s' "${arg#--query=}" | base64 | tr -d '\n')"
    fi
    args+=("$arg")
  done

  local output status=0
  # Git Bash would otherwise rewrite an argument that looks like a path.
  output="$(MSYS2_ARG_CONV_EXCL='*' java -jar "$jar" \
    --spring.profiles.active=tools "--tool=$name" ${args[@]+"${args[@]}"})" || status=$?

  if [ -z "$output" ]; then
    startup_failed "$status"
  fi
  printf '%s\n' "$output"
  exit "$status"
}

find_jar() {
  local candidate
  for candidate in target/rag-system-*.jar; do
    if [ -f "$candidate" ]; then
      printf '%s' "$candidate"
      return
    fi
  done
}

startup_failed() {
  local status="$1"
  printf '%s\n' '{"error":{"code":"STARTUP_FAILED","message":"The app failed to start. Check the environment variables listed in CLAUDE.md. Details are on stderr."}}'
  if [ "$status" -eq 0 ]; then
    status=1
  fi
  exit "$status"
}

load_env() {
  if [ -f .env ]; then
    set -a
    # A .env saved on Windows has CRLF endings, which would end up inside the values.
    . <(tr -d '\r' < .env)
    set +a
  fi
}

# The sidecar's own virtual environment when there is one.
sidecar_python() {
  local candidate
  for candidate in eval/sidecar/.venv/Scripts/python.exe eval/sidecar/.venv/bin/python; do
    if [ -x "$candidate" ]; then
      printf '%s' "$candidate"
      return
    fi
  done
  command -v python3 || command -v python
}
