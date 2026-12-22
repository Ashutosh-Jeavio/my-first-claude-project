#!/usr/bin/env bash
set -euo pipefail
. "$(dirname "$0")/_common.sh"
run_tool check_pgvector "$@"
