# AGENTS.md

`llllllllqq/hellopar` is a slim GitHub fork of Parchive/par2cmdline with an
Android GUI. The shipped artifact is an `arm64-v8a` APK.

## Fork scope
- `src/`, `include/`, `cmake/`, `libs/` and the root `CMakeLists.txt` are
  upstream and read-only, except the documented slim patch: the test block is
  removed and `PAR2_BUILD_TESTS` defaults to OFF.
- Upstream `tests/`, `man/`, `CMakePresets.json`, `cmake/toolchains/`,
  `build-check-*`/`build-push`/`build-release` workflows and release notes
  were removed on purpose. Do not reintroduce them.
- Our code lives in `android/`, `jni/`, `.agents/`, `scripts/`, `docs/`,
  Gradle files and `.github/workflows/`. A smaller tree is the goal.

## Before editing
1. Read `.agents/MODULES.md`; identify the module ids you will touch.
2. Read only those modules' `maps/` and `decisions/`. Do not load unrelated
   modules.
3. Expand into source only to answer a named question; stop when behavior,
   boundaries, invariants and the verification path are clear.
4. Run `git log --oneline -10 -- <paths>` for files you will change.
5. Prefer an existing decision. To replace one, add `SUPERSEDES:` and why.

## While editing
- Smallest correct change. No drive-by refactors, renames or reformatting.
- C++: no exception may cross JNI; every entry point catches and returns a
  result code.
- Kotlin: immutable UI state; engine calls on `Dispatchers.IO`; no business
  logic in Composables.
- No network permission, analytics or telemetry.
- GPL-2.0-or-later; every new source file needs an SPDX header.
- Ship arm64 only. `x86_64` is a debug-only emulator ABI selected with
  `-PandroidAbi=x86_64`; never publish it.

## After editing
- Do not build locally. Push and let GitHub Actions verify.
- Required checks: `knowledge` and `android`; device-code changes also need
  `device` from `ci-device`.
- A claim without a CI run URL is not evidence. Read `--log-failed` first.
- Non-trivial changes need one structured commit with `MODULE:`, `WHY:`,
  `ALTERNATIVES:`, `CHOSEN:`, `TRADEOFFS:`, `RISKS:`, `TESTS:` (and
  `SUPERSEDES:` when replacing a decision).
- If behavior changed, refresh the affected map; otherwise report
  `map stale: <module-id>`.
- Put unresolved bugs in the map's `Confirmed bugs / technical debt`.

## Facts
- Maps describe today, not plans; no `path:line` references.
- Low-confidence claims go to `Open questions`.
- When unsure, say "unverified" and propose the cheapest CI check.

## Local policy
- Allowed: editing, `git`, `gh`, text search, stdlib-only `scripts/check_*.py`.
- Not allowed: installing or running SDK/NDK/CMake/Gradle/emulator/Docker.
