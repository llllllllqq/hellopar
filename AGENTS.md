# AGENTS.md

This repository is `llllllllqq/hellopar`, a GitHub fork of Parchive/par2cmdline
with an Android GUI. `src/`, `include/`, `cmake/`, `libs/`, `man/`, `tests/`,
`README.md` and the root `CMakeLists.txt` are upstream and read-only for us.
Our code lives in `android/`, `jni/`, `.agents/`, `scripts/`, `docs/`, Gradle
files and `.github/workflows/`.

## Before editing

1. Read `.agents/MODULES.md`; identify the module ids you will touch.
2. Read only those modules' `maps/` and `decisions/`. Do not load unrelated
   modules.
3. Expand into source only to answer a named question. Stop as soon as
   behavior, boundaries, invariants and the verification path are clear.
4. Run `git log --oneline -10 -- <paths>` for files you will change.
5. Prefer an existing decision over inventing a new one. To replace one, add
   `SUPERSEDES:` and explain why.

## While editing

- Smallest correct change. No drive-by refactors, renames or reformatting.
- Never edit upstream paths. If an upstream patch is unavoidable, put it in
  `patches/`, add a decision block, and prefer sending it upstream.
- C++: no exception may cross a JNI boundary; every entry point catches and
  returns a result code.
- Kotlin: UI state is immutable; engine calls run on `Dispatchers.IO`; no
  business logic inside Composables.
- No network permission, analytics or telemetry.
- The app is GPL-2.0-or-later; every new source file needs an SPDX header.

## After editing

- Do not build locally. Push the branch and let GitHub Actions verify.
- Required checks: `knowledge`, `native-host`, `android`; device changes also
  need `device`.
- A claim without a CI run URL is not evidence. Read `--log-failed` first.
- Non-trivial changes need one structured commit with:
  `MODULE:`, `WHY:`, `ALTERNATIVES:`, `CHOSEN:`, `TRADEOFFS:`, `RISKS:`,
  `TESTS:` (and `SUPERSEDES:` when replacing a decision).
- If behavior changed, refresh the affected map. If you cannot, report
  `map stale: <module-id>` instead of silently leaving it wrong.
- Put unresolved bugs in the map's `Confirmed bugs / technical debt`;
  remove them when fixed.

## Facts

- Maps describe how it works today; they contain no `path:line` references.
- Low-confidence claims go to `Open questions`, not into prose.
- When unsure, say "unverified" and propose the cheapest CI check.

## Local policy

- Allowed locally: editing, `git`, `gh`, text search, and the stdlib-only
  `scripts/check_*.py`.
- Not allowed: installing or running SDK/NDK/CMake/Gradle/emulator/Docker.
