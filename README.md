# HelloPar — Android GUI for par2cmdline

HelloPar is an Android GUI for [par2cmdline](https://github.com/Parchive/par2cmdline),
built on the upstream `libpar2`. It is a **slim GitHub fork**: only what the
Android app needs is kept.

Status: **M1 complete (2026-12-05)**. The demo screen prepares a 64 MB file,
creates a 10% PAR2 set, verifies it, flips one byte, repairs it and verifies
again. Evidence: [M1 round](docs/rounds/001-m1-engine.md). Real file selection,
all-files access and a foreground service arrive in M2.

## What was removed from upstream

The fork is deliberately smaller than par2cmdline:

- upstream CI: `build-check-windows/macos/freebsd/mingw/linux-cross/...`,
  `build-push.yml`, `build-release.yml` — only `ci-fast` and `ci-device` remain;
- upstream `tests/`, `man/`, `CMakePresets.json`, `cmake/toolchains/`,
  `build/` scripts, release notes and packaging files;
- `PAR2_BUILD_TESTS` now defaults to OFF; the upstream test block is removed.

`src/`, `include/`, `cmake/`, `libs/` and the root `CMakeLists.txt` stay
because upstream `libpar2` needs them; the only root CMake change is the
documented test removal. The CLI code is still compiled by the upstream CMake
but is not packaged into the APK.

## Build and test

There is no local toolchain. Everything runs in GitHub Actions:

- `.github/workflows/ci-fast.yml` — knowledge checks, Android lint, unit
  tests, arm64 `assembleDebug`, and an assertion that the APK has no x86_64
  library.
- `.github/workflows/ci-device.yml` — builds an x86_64 debug APK for the
  emulator (`-PandroidAbi=x86_64`), runs the two instrumented tests, then
  verifies the produced PAR2 set with a host-built upstream `par2`.

Download the debug APK from the `android-debug` artifact of a green
`ci-fast` run. The release build uses the default arm64 ABI.

## Layout

```text
android/   Kotlin + Jetpack Compose app (shell, domain, native, storage)
jni/       JNI bridge linked against upstream libpar2
.agents/   module registry, maps, decisions, skills
scripts/   knowledge/commit/upstream-diff checks, device E2E
docs/      plan, rounds, milestones
```

## License

GPL-2.0-or-later. See `COPYING` and `NOTICE`. This project is not affiliated
with the Parchive project; "par2" refers to the file format and the upstream
tool.

## Documentation

- [M1 round](docs/rounds/001-m1-engine.md)
- [Overall plan](docs/plan/01-overall-plan.md)
- [CI pipeline](docs/plan/02-ci-pipeline.md)
- [Knowledge system](docs/plan/03-knowledge-system.md)
