#!/usr/bin/env bash
# Downloads a portable Eclipse Temurin JDK 21 into .jdk/ for building this mod.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JDK_DIR="$ROOT/.jdk"

if [ -x "$JDK_DIR/Contents/Home/bin/java" ]; then
    echo "JDK already installed at .jdk/"
    "$JDK_DIR/Contents/Home/bin/java" -version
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
TMP="$(mktemp -d)"
TAR="$TMP/jdk21.tar.gz"

echo "Downloading Temurin JDK 21 for ${OS}-${ADOPTIUM_ARCH}..."
curl -fsSL \
    "https://api.adoptium.net/v3/binary/latest/21/ga/${OS}/${ADOPTIUM_ARCH}/jdk/hotspot/normal/eclipse?project=jdk" \
    -o "$TAR"

echo "Extracting to .jdk/ ..."
rm -rf "$JDK_DIR"
mkdir -p "$JDK_DIR"
tar -xzf "$TAR" -C "$JDK_DIR" --strip-components=1
rm -rf "$TMP"

echo "Done."
"$JDK_DIR/Contents/Home/bin/java" -version
echo ""
echo "You can now run: ./gradlew build"
