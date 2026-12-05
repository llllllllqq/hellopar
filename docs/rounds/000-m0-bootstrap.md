# M0 · CI-only bootstrap

> Historical: this round predates the 2026-12-05 slim fork. The `native-host`
> job and upstream test suite were removed afterwards; see `README.md`.

Date: 2026-12-05
Status: complete

## Goal

Prove that the project can be developed with **zero local toolchain**: a
public fork, a knowledge layer, a GitHub Actions fast lane, and an Android APK
whose UI reads the linked libpar2 version through JNI.

## Delivered

- Fork `llllllllqq/hellopar` of `Parchive/par2cmdline`, `main` pinned to
  `v2.0.0`; upstream files untouched.
- `AGENTS.md`, `.agents/MODULES.md` (9 existing modules), map/decision
  templates, and stdlib-only knowledge/commit/upstream-diff checks.
- Gradle 8.13 + AGP 8.13.2 + Kotlin 2.2.21 + Compose, minSdk 26, target 36,
  `arm64-v8a` + `x86_64`.
- `jni/CMakeLists.txt` builds upstream `libpar2` as a subproject and links
  `libpar2jni.so`; `nativeVersion()` returns `par2cmdline 2.0.0`.
- `ci-fast` (knowledge, native-host, android), `runner-probe`, and
  `device-smoke` workflows.

## Evidence

| Check | Run | Result |
|---|---|---|
| ci-fast (first) | [47513503293](https://github.com/llllllllqq/hellopar/actions/runs/47513503293) | knowledge 8s, native-host 1m31s, android 3m10s |
| ci-fast (after KVM fix) | [47514480530](https://github.com/llllllllqq/hellopar/actions/runs/47514480530) | green |
| runner-probe | [47514481870](https://github.com/llllllllqq/hellopar/actions/runs/47514481870) | green, emulator booted |
| device-smoke | [47514998848](https://github.com/llllllllqq/hellopar/actions/runs/47514998848) | green, app launched |

Artifacts inspected:

- `android-debug` APK: 12 MB, contains `lib/arm64-v8a/libpar2jni.so` (331,800 B)
  and `lib/x86_64/libpar2jni.so` (324,624 B).
- `uiautomator` hierarchy contains `par2cmdline 2.0.0`; screenshot shows the
  HelloPar screen with that version string.
- `zipalign -c -P 16` passed in the android job.

## What broke and why

1. **runner-probe hung at emulator boot.** `/dev/kvm` is `root:kvm 0660`; the
   runner user could not open it, so the action fell back to `-accel off`,
   and emulator 37.3.10 refuses software CPU emulation. Fix: `chmod 666
   /dev/kvm` in a step before the action. Boot then took ~27 s.
2. **device-smoke failed at setup-android.** Without a `packages` input the
   action runs `sdkmanager tools`, which no longer exists. Fix: remove the
   step; the hosted image already has platform-tools.
3. **device-smoke asserted on an empty `$APK`.** `android-emulator-runner`
   executes each `script` line in its own shell, so variables do not survive.
   Fix: one `scripts/device-smoke.sh` invoked as a single line.

## Leftovers for M1

- Wire device tests into `ci-device` and stop relying on a manual run id.
- First two maps: `jni/bridge`, `android/domain` (domain module lands in M1).
- Branch protection for `knowledge`/`native-host`/`android` (not enabled yet).
- Keep `device-smoke` as a release-gate smoke; remove the `run_id` input once
  `ci-device` downloads artifacts directly.
