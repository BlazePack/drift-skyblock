#!/usr/bin/env bash
# Fails if the built jar lacks something /drift update relies on.
set -euo pipefail
cd "$(dirname "$0")/.."
jar=$(ls build/libs/drift-*.jar | grep -v -- '-sources.jar$' | head -1)
contents=$(unzip -Z1 "$jar")
for f in dev/drift/boot/Boot.class \
         dev/drift/boot/DriftModule.class \
         dev/drift/boot/UpdateHelper.class \
         dev/drift/DriftModuleImpl.class \
         dev/drift/automation/LowballStartLoop.class \
         mod.properties drift.mixins.json fabric.mod.json; do
  grep -qxF "$f" <<<"$contents" || { echo "missing $f in $jar" >&2; exit 1; }
done
# A live update can't read jars inside the jar. SQLite is the one library kept there: it comes from
# the installed jar, and a new version of it needs a restart.
extra=$(grep '^META-INF/jars/.*\.jar$' <<<"$contents" | grep -v '/sqlite-jdbc-' || true)
[ -z "$extra" ] || { echo "unexpected nested jar: $extra" >&2; exit 1; }
# Code that registers with Fabric outside the loader would keep running old code after an update.
if grep -rnE 'Events?\.[A-Z_]+\.register|HudElementRegistry\.|EVENT\.register' src/main/kotlin/dev/drift --include='*.kt' | grep -v '/drift/boot/'; then
  echo "register Fabric events in dev/drift/boot only (see DriftModule)" >&2; exit 1
fi
echo "ok: $jar"
