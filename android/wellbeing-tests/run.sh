#!/usr/bin/env bash
# JVM tests for the pure reminder-schedule and usage-analysis logic. Requires: brew install kotlin
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; out="$(mktemp -d)"; trap 'rm -rf "$out"' EXIT
kotlinc "$here"/../app/src/main/java/com/pocketpal/wellbeing/*.kt -d "$out/lib.jar" 2>&1 | grep -v '^warning' || true
kotlinc "$here/WellbeingTest.kt" -cp "$out/lib.jar" -d "$out/test.jar" 2>&1 | grep -v '^warning' || true
kotlin -cp "$out/lib.jar:$out/test.jar" WellbeingTestKt
