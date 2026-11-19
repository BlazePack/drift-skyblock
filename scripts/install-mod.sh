#!/usr/bin/env bash
# Build the remapped Drift JAR and copy it into a Minecraft mods folder.
#
# Usage:
#   ./scripts/install-mod.sh                  # uses DRIFT_MODS_DIR or prompts
#   DRIFT_MODS_DIR=~/…/mods ./scripts/install-mod.sh
#   ./scripts/install-mod.sh /path/to/mods
#
# Then restart (or relaunch) Minecraft / the launcher instance so Fabric reloads the JAR.
# Most code changes cannot hot-reload into a running client — see DEV_WORKFLOW.md.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ -x "$ROOT/.jdk/bin/java" ]; then
  export JAVA_HOME="$ROOT/.jdk"
elif [ -x "$ROOT/.jdk/Contents/Home/bin/java" ]; then
  export JAVA_HOME="$ROOT/.jdk/Contents/Home"
fi

MODS_DIR="${1:-${DRIFT_MODS_DIR:-}}"
if [ -z "$MODS_DIR" ]; then
  # Common defaults — first existing wins
  candidates=(
    "$HOME/Library/Application Support/minecraft/mods"
    "$HOME/.minecraft/mods"
    "$HOME/.local/share/PrismLauncher/instances"
  )
  for c in "${candidates[@]}"; do
    if [ -d "$c" ] && [[ "$c" == */mods ]]; then
      MODS_DIR="$c"
      break
    fi
  done
fi

if [ -z "$MODS_DIR" ] || [ ! -d "$MODS_DIR" ]; then
  cat >&2 <<'EOF'
No mods folder found.

Set DRIFT_MODS_DIR to your instance mods directory, or pass it as an argument:

  DRIFT_MODS_DIR="/path/to/mods" ./scripts/install-mod.sh
  ./scripts/install-mod.sh "/path/to/mods"

Tips:
  - Modrinth App: instance → Open folder → mods
  - Prism / MultiMC: instance → .minecraft/mods
  - Vanilla macOS: ~/Library/Application Support/minecraft/mods
  - Vanilla Linux: ~/.minecraft/mods
EOF
  exit 1
fi

echo "==> Building Drift (./gradlew b)…"
./gradlew b --quiet

shopt -s nullglob
jars=(build/libs/drift-*.jar)
filtered=()
for j in "${jars[@]}"; do
  case "$j" in
    *-sources.jar|*-javadoc.jar|*-dev.jar|*-dev-shadow.jar) continue ;;
    *) filtered+=("$j") ;;
  esac
done

if [ "${#filtered[@]}" -eq 0 ]; then
  echo "No remapped Drift JAR in build/libs/" >&2
  ls -la build/libs/ >&2 || true
  exit 1
fi

JAR="${filtered[0]}"
BASENAME="$(basename "$JAR")"

echo "==> Removing older drift-*.jar from $MODS_DIR"
find "$MODS_DIR" -maxdepth 1 -type f -name 'drift-*.jar' -print -delete || true

echo "==> Installing $BASENAME → $MODS_DIR/"
cp -f "$JAR" "$MODS_DIR/$BASENAME"

echo ""
echo "Installed: $MODS_DIR/$BASENAME"
echo "Restart Minecraft (fully quit the client) so Fabric loads this JAR."
echo "For local hotswap limits and the fastest loop, see DEV_WORKFLOW.md"
