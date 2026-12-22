#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
. "$here/_common.sh"
cd "$here/../.."

test_class=""
for arg in "$@"; do
  case "$arg" in --test-class=*) test_class="${arg#--test-class=}" ;; esac
done

if [[ "$test_class" =~ ^[A-Z][A-Za-z0-9_]*(Test|IT)$ ]]; then
  rm -f target/surefire-reports/TEST-*."$test_class".xml target/failsafe-reports/TEST-*."$test_class".xml
  ./mvnw -q -P integration "-Dtest=$test_class" "-Dit.test=$test_class" \
    -Dsurefire.failIfNoSpecifiedTests=false -Dfailsafe.failIfNoSpecifiedTests=false verify >&2 || true
fi

run_tool run_ingestion_test "$@"
