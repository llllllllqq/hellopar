#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-2.0-or-later
# Runs inside the android-emulator-runner script on API 34.
set -euo pipefail

PACKAGE="io.github.llllllllqq.hellopar"
ACTIVITY="$PACKAGE/.shell.MainActivity"

APK=$(find app -name 'android-debug.apk' | head -1)
test -n "$APK"
echo "installing $APK"

adb install -r "$APK"
adb shell am start -W -n "$ACTIVITY"
sleep 3

# The process must still be alive after the first frame.
adb shell pidof "$PACKAGE"

# Compose exposes its text through accessibility, so uiautomator is a cheap
# runtime assertion that the JNI version call actually reached the screen.
adb shell uiautomator dump /sdcard/window.xml
adb pull /sdcard/window.xml window.xml
grep -q 'par2cmdline 2.0.0' window.xml

adb exec-out screencap -p > app.png
adb logcat -d > logcat.txt
