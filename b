#!/usr/bin/env bash
# Shortcut: build mod JAR (same as ./gradlew b)
set -euo pipefail
cd "$(dirname "$0")"
exec ./gradlew b "$@"
