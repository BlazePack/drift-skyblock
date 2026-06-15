#!/usr/bin/env bash
# Shortcut: run dev client (same as ./gradlew r)
set -euo pipefail
cd "$(dirname "$0")"
exec ./gradlew r "$@"
