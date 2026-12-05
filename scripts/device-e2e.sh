#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-2.0-or-later
# Runs inside android-emulator-runner on API 34. Executes the M1 E2E test and
# pulls its artifacts for the host-side cross-check.
set -euo pipefail

PACKAGE="io.github.llllllllqq.hellopar"
mkdir -p artifacts

dump_logs() {
  adb logcat -d > artifacts/logcat.txt 2>/dev/null || true
}
trap dump_logs EXIT

./gradlew --no-daemon :android:connectedDebugAndroidTest

adb pull "/sdcard/Android/data/$PACKAGE/files/e2e" artifacts/e2e
test -n "$(find artifacts/e2e -name '*.par2' -print -quit)"
