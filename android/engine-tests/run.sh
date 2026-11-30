#!/usr/bin/env bash
# Compiles the pure-Kotlin character engine (no Android deps) and runs the headless simulation tests.
# Requires: kotlinc (brew install kotlin). Usage: ./android/engine-tests/run.sh
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
kotlinc "$here"/../app/src/main/java/com/pocketpal/character/*.kt -d "$out/engine.jar" 2>&1 | grep -v '^warning' || true
kotlinc "$here/SimTest.kt" -cp "$out/engine.jar" -d "$out/test.jar" 2>&1 | grep -v '^warning' || true
kotlin -cp "$out/engine.jar:$out/test.jar" SimTestKt
