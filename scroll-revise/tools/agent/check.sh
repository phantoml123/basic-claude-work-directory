#!/usr/bin/env bash
# What every change must pass before it's submitted: the unit tests (rules, balance, Robolectric screenshots in
# app/build/shots/) and a debug APK build. Usage: tools/agent/check.sh [--quick]   (--quick: Moon/planet tests only)
set -euo pipefail
cd "$(dirname "$0")/../.."
if [ "${1:-}" = --quick ]; then ./gradlew testDebugUnitTest --tests 'com.scrollrevise.app.planet.*'
else ./gradlew testDebugUnitTest assembleDebug; fi
echo "CHECK PASSED"
