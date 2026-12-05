# HelloPar — Android GUI for par2cmdline

HelloPar is an Android GUI for [par2cmdline](https://github.com/Parchive/par2cmdline),
built on top of the upstream library (`libpar2`). It is a **GitHub fork** of
par2cmdline: the upstream sources stay untouched; the Android app lives in
`android/`, the JNI bridge in `jni/`, and the AI knowledge layer in `.agents/`.

Status: **M0 complete (2026-12-05)** — the app launches and shows the
upstream par2cmdline version reported through JNI. Create/verify/repair
arrive in M1. Evidence: [M0 round](docs/rounds/000-m0-bootstrap.md).

## Build and test

There is no local toolchain. Everything runs in GitHub Actions:

- `.github/workflows/ci-fast.yml` — knowledge checks, upstream `ctest`,
  Android lint/unit tests/`assembleDebug`.
- `.github/workflows/runner-probe.yml` — manual environment probe for the
  runner (CMake, JDK, SDK/NDK, KVM, emulator boot).

Download the debug APK from the `android-debug` artifact of a green
`ci-fast` run.

## Layout

```text
android/   Kotlin + Jetpack Compose app
jni/       JNI bridge linked against upstream libpar2
.agents/   module registry, maps, decisions, skills
scripts/   knowledge/commit/upstream-diff checks
docs/      plan, design, rounds, release notes
```

## License

GPL-2.0-or-later. See `COPYING` and `NOTICE`. This project is not affiliated
with the Parchive project; "par2" refers to the file format and the upstream
tool.

## Documentation

- [Overall plan](docs/plan/01-overall-plan.md)
- [CI pipeline](docs/plan/02-ci-pipeline.md)
- [Knowledge system](docs/plan/03-knowledge-system.md)
