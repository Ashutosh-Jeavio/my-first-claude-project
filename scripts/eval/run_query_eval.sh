#!/usr/bin/env bash
# Runs the query evaluation against the configured database, with the real API keys.
# Results: target/eval/results-<timestamp>.json
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../.."

if [ -f .env ]; then
  set -a
  # A .env saved on Windows has CRLF endings, which would end up inside the values.
  . <(tr -d '\r' < .env)
  set +a
fi

# The connector root has to exist when the application starts.
mkdir -p target/eval/corpus
./mvnw -q -DskipTests package

jar=""
for candidate in target/rag-system-*.jar; do
  if [ -f "$candidate" ]; then
    jar="$candidate"
    break
  fi
done

java -jar "$jar" --spring.profiles.active=eval
