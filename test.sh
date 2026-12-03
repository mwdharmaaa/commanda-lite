#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

echo "Running unit tests inside isolated Docker container (50% host resource cap)..."
docker run --rm \
  --cpus="1" \
  --memory="3g" \
  -v commanda_lite_gradle_cache:/root/.gradle \
  -v "$ROOT_DIR":/workspace \
  -w /workspace \
  ghcr.io/cirruslabs/flutter:3.27.1 \
  bash -lc "./gradlew testDebugUnitTest --no-daemon && chown -R $(id -u):$(id -g) /workspace/app/build"
