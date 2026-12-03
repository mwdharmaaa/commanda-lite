#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR="$ROOT_DIR/dist"
mkdir -p "$DIST_DIR"

echo "Building Commanda Lite ARM64 APK inside isolated Docker container (50% host resource cap)..."
docker run --rm \
  --cpus="1" \
  --memory="3g" \
  -v commanda_lite_gradle_cache:/root/.gradle \
  -v "$ROOT_DIR":/workspace \
  -w /workspace \
  ghcr.io/cirruslabs/flutter:3.27.1 \
  bash -lc "
    set -euo pipefail
    ./gradlew testDebugUnitTest assembleDebug assembleRelease --no-daemon
    cp app/build/outputs/apk/debug/app-debug.apk /workspace/dist/commanda-lite-debug.apk
    cp app/build/outputs/apk/release/app-release.apk /workspace/dist/commanda-lite-release.apk
    chown -R $(id -u):$(id -g) /workspace/dist /workspace/app/build
  "

ls -lh "$DIST_DIR"/*.apk
