# M1 · libpar2 through JNI

Date: 2026-12-05
Status: complete

## Goal

Replace the version-only JNI call with a real engine: create, verify, repair
and cancel a 64 MB set, show phase progress in Compose, and prove the result
with an instrumented test plus an upstream `par2` cross-check.

## Delivered

- `jni/bridge`: blocking `nativeCreate`/`nativeVerify`/`nativeRepair`/
  `nativeCancel`; `ObserverBridge` forwards set info, progress, per-file
  results, errors, warnings and verify summaries to Kotlin.
- `android/domain`: `Par2Engine`, request/event/result models and phase mapping.
- `android/native`: `NativePar2Engine` + `NativeCallback`; one operation at a
  time, `cancel()` from any thread.
- `android/storage`: 64 MB app-private demo workspace and a single-byte
  corruption helper.
- `android/shell`: Prepare 64 MB / Create / Verify / Corrupt byte / Repair /
  Cancel, with progress, phase, summary, result and a bounded log.
- `ci-device`: builds both APKs, installs them, runs the E2E with
  `am instrument`, reads the fixture through `run-as`, then verifies the set
  with a host-built upstream `par2`.

## Evidence

| Item | Value |
|---|---|
| ci-fast | [47517695808](https://github.com/llllllllqq/hellopar/actions/runs/47517695808) green |
| ci-device | [47517695123](https://github.com/llllllllqq/hellopar/actions/runs/47517695123) green |
| E2E output | `OK (1 test)`; `Time: 24.101` |
| Fixture | 64 MB, 2000 source blocks, 10% redundancy, 9 PAR2 files |
| Events observed | 457 |
| SHA-256 | `b036e3dbfdb5b3c7b9fca40022e9865c5ada53c07c92b046ec0ec53bcedc835f` before corruption and after repair |
| Upstream check | `Target: "data.bin" - found.` / `All files are correct, repair is not required.` |

Artifacts: `device-e2e` contains `instrument.txt`, `e2e/data.bin`, nine
`.par2` files, `e2e/result.txt` and `logcat.txt`.

## What broke and why

1. **External app files were invisible to `adb pull`.** On API 34 the fixture
   lived in `/sdcard/Android/data/<pkg>/files/e2e`; adb shell could not stat it
   through scoped storage. Fix: keep the fixture in the app's internal
   `filesDir` and stream it with `adb exec-out run-as <pkg> cat`.
2. **`run-as` said "unknown package".** `connectedDebugAndroidTest` passes,
   then Gradle uninstalls the app before the script can read it. Fix: build
   both APKs, `adb install` them, run `am instrument -w -r`, assert
   `OK (1 test)`, and only then read through `run-as`.

Both failures were in artifact transfer, not in the par2 code; the test itself
passed on both attempts.

## Leftovers for M2

- Non-ASCII path conversion at the JNI boundary (`GetStringUTFChars` is
  modified UTF-8).
- Real file selection and all-files access; the demo workspace is app-private.
- Foreground service, notifications and process-death recovery.
- API 36 device matrix and a UI screenshot in the smoke workflow.
