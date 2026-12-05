#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-2.0-or-later
# Runs inside android-emulator-runner on API 34. Installs the debug app and its
# instrumentation APK, runs the M1 E2E test, and pulls the fixture while the
# package is still installed.
set -euo pipefail

PACKAGE="io.github.llllllllqq.hellopar"
RUNNER="$PACKAGE.test/androidx.test.runner.AndroidJUnitRunner"
mkdir -p artifacts

dump_logs() {
  adb logcat -d > artifacts/logcat.txt 2>/dev/null || true
}
trap dump_logs EXIT

./gradlew --no-daemon -PandroidAbi=x86_64 :android:assembleDebug :android:assembleDebugAndroidTest

APP_APK=$(find android/build/outputs/apk/debug -name '*.apk' | head -1)
TEST_APK=$(find android/build/outputs/apk/androidTest/debug -name '*.apk' | head -1)
test -n "$APP_APK"
test -n "$TEST_APK"

adb install -r "$APP_APK"
adb install -r "$TEST_APK"
adb shell am instrument -w -r "$RUNNER" | tee artifacts/instrument.txt
grep -q 'OK (2 tests)' artifacts/instrument.txt

# connectedDebugAndroidTest uninstalls the app afterwards, so this script runs
# am instrument directly and reads the app-private fixture through run-as.
rm -rf artifacts/e2e
mkdir -p artifacts/e2e
adb shell run-as "$PACKAGE" ls files/e2e | tr -d '\r' | while IFS= read -r name; do
  test -n "$name" || continue
  adb exec-out run-as "$PACKAGE" cat "files/e2e/$name" > "artifacts/e2e/$name"
done
test -n "$(find artifacts/e2e -name '*.par2' -print -quit)"
