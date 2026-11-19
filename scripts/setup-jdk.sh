#!/usr/bin/env bash
# Downloads a portable Eclipse Temurin JDK 21 into .jdk/ for building this mod.
# Supports Linux layout (.jdk/bin/java) and macOS layout (.jdk/Contents/Home/bin/java).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JDK_DIR="$ROOT/.jdk"

resolve_java() {
    if [ -x "$JDK_DIR/bin/java" ]; then
        echo "$JDK_DIR/bin/java"
    elif [ -x "$JDK_DIR/Contents/Home/bin/java" ]; then
        echo "$JDK_DIR/Contents/Home/bin/java"
    else
        echo ""
    fi
}

EXISTING="$(resolve_java)"
if [ -n "$EXISTING" ]; then
    echo "JDK already installed at .jdk/"
    "$EXISTING" -version
    exit 0
fi

ARCH="$(uname -m)"
case "$ARCH" in
    arm64|aarch64) ADOPTIUM_ARCH="aarch64" ;;
    x86_64) ADOPTIUM_ARCH="x64" ;;
    *)
        echo "Unsupported CPU architecture: $ARCH"
        exit 1
        ;;
esac

OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
case "$OS" in
    darwin) ADOPTIUM_OS="mac" ;;
    linux) ADOPTIUM_OS="linux" ;;
    *)
        echo "Unsupported OS: $OS (need mac or linux)"
        exit 1
        ;;
esac

TMP="$(mktemp -d)"
TAR="$TMP/jdk21.tar.gz"

echo "Downloading Temurin JDK 21 for ${ADOPTIUM_OS}-${ADOPTIUM_ARCH}..."
curl -fsSL \
    "https://api.adoptium.net/v3/binary/latest/21/ga/${ADOPTIUM_OS}/${ADOPTIUM_ARCH}/jdk/hotspot/normal/eclipse?project=jdk" \
    -o "$TAR"

echo "Extracting to .jdk/ ..."
rm -rf "$JDK_DIR"
mkdir -p "$JDK_DIR"
tar -xzf "$TAR" -C "$JDK_DIR" --strip-components=1
rm -rf "$TMP"

JAVA_BIN="$(resolve_java)"
if [ -z "$JAVA_BIN" ]; then
    echo "JDK extract finished but java binary not found under .jdk/" >&2
    exit 1
fi

echo "Done."
"$JAVA_BIN" -version
echo ""
echo "You can now run: ./gradlew build"
