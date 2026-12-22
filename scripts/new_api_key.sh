#!/usr/bin/env bash
# Prints a new API key and the SHA-256 to put under rag.security.callers. The key is shown once.
set -euo pipefail
key="$(openssl rand -base64 32 | tr '+/' '-_' | tr -d '=\r\n')"
hash="$(printf '%s' "$key" | sha256sum | cut -d' ' -f1)"
printf 'key (shown once): %s\nkey-sha256:       %s\n' "$key" "$hash"
