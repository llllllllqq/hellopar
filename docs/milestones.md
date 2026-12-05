# Milestones and durable facts

Cross-change facts that should not live in a module map: CI environment,
device matrix, benchmark conditions, known flaky steps.

## CI environment (probed 2026-12-05)

| Item | Value |
|---|---|
| Runner | `ubuntu-24.04`, 4 vCPU, 15 GiB RAM, `/dev/kvm` present |
| Host CMake | 3.31.6 |
| JDK | Temurin 17.0.21.1 |
| Preinstalled NDK | 27.3.13750724, 29.0.14206865, 30.0.16248370 |
| Installed for the build | NDK 28.2.13676358, CMake 3.22.1, platform 36, build-tools 36.0.0 |
| Emulator | 37.3.10.0, API 34 `google_apis;x86_64`, cold boot ~27 s after KVM fix |

## CI gotchas

- `/dev/kvm` is `root:kvm 0660`; every emulator job needs
  `sudo chmod 666 /dev/kvm` before `android-emulator-runner`.
- `android-actions/setup-android` without `packages` runs the removed
  `sdkmanager tools` package and fails. Pass explicit packages.
- `android-emulator-runner` runs each `script` line in a separate shell;
  put multi-step scenarios in a script file.
- `gh run view --log` needs a writable cache; locally set
  `XDG_CACHE_HOME=$PWD/.cache`.

## Device matrix

| API | Status | Notes |
|---|---|---|
| 34 | green (smoke) | `google_apis;x86_64`, pixel_6 profile |
| 36 | planned | add in `ci-device` after M1 |
| 26 / 30 | nightly | minSdk 26; SAF/all-files behavior differs |

## Performance

Not measured yet. M3 adds a 1 GB benchmark; shared-runner numbers are only a
trend, not a release gate.

## M1 instrumented E2E (2026-12-05)

- Fixture: 64 MB deterministic file, 2000 source blocks, 10% redundancy,
  200 recovery blocks, 9 PAR2 files.
- API 34 `google_apis;x86_64`, KVM: create + verify + corrupt + verify +
  repair + verify took 24.1 s; the observer produced 457 events.
- Test package: `io.github.llllllllqq.hellopar.test`; runner:
  `androidx.test.runner.AndroidJUnitRunner`.
- `connectedDebugAndroidTest` uninstalls the app after the run, so a post-run
  `run-as` fails with "unknown package". The CI script installs both APKs and
  runs `am instrument -w -r` itself.
- `adb pull /sdcard/Android/data/<pkg>/files/...` is blocked by scoped
  storage; use the internal `filesDir` plus `run-as`/`adb exec-out`.
- Upstream `par2 verify` accepts the app's set: all files correct after repair.

## Slim fork (2026-12-05)

- Removed upstream CI: all `build-check-*`, `build-push.yml`,
  `build-release.yml`, `dependabot.yml`, plus the local `runner-probe` and
  `device-smoke` helpers. Only `ci-fast` and `ci-device` remain.
- Removed `tests/`, `man/`, `build/`, `cmake/toolchains/`, `CMakePresets.json`,
  `AUTHORS`, `ChangeLog`, `ROADMAP`, `valgrind.supp`. `PAR2_BUILD_TESTS`
  defaults to OFF and its CMake block is gone.
- The shipped APK is `arm64-v8a` only. `x86_64` is a debug-only emulator ABI:
  `ci-device` passes `-PandroidAbi=x86_64`; `ci-fast` rejects an APK containing
  `lib/x86_64/`.
- `ci-fast` now has two jobs, `knowledge` and `android`; `native-host` and the
  78 upstream tests are no longer part of the fork's verification.

## M1 final (slim fork, 2026-12-05)

- `ci-fast` [47519531028](https://github.com/llllllllqq/hellopar/actions/runs/47519531028)
  built the arm64 debug APK in 1m52s and rejected any `lib/x86_64/` entry.
- `ci-device` [47519530980](https://github.com/llllllllqq/hellopar/actions/runs/47519530980)
  ran two tests (`OK (2 tests)`, 22.8 s) and the host `par2` cross-check in 49 s.
- Device build: `-PandroidAbi=x86_64`; shipped build: default `arm64-v8a`.
- The E2E fixture is retained across tests; only `copyArtifacts` clears its own
  output directory.
