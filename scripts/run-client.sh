#!/usr/bin/env bash
# Launches Minecraft 1.21.9 with Drift + Microsoft login (DevLogin).
# First run: watch the terminal for a microsoft.com/link code and sign in once.
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew r
