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

# App-private files are not readable by `adb pull` on modern Android. The
# debug build is debuggable, so read them through run-as instead.
rm -rf artifacts/e2e
mkdir -p artifacts/e2e
adb shell run-as "$PACKAGE" ls files/e2e | tr -d '\r' | while IFS= read -r name; do
  test -n "$name" || continue
  adb exec-out run-as "$PACKAGE" cat "files/e2e/$name" > "artifacts/e2e/$name"
done
test -n "$(find artifacts/e2e -name '*.par2' -print -quit)"
