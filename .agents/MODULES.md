# MODULES

Registry of the modules an AI session may touch. Each row is a stable id, a
one-line responsibility, the path that implements it, and its map priority.
Ids are lowercase letters, digits and hyphens; `/` nests a module.

Only list modules that already exist. Add rows when code lands, not before.
`scripts/check_knowledge.py` verifies that every path exists.

| ID | Responsibility | Path | Map |
|---|---|---|---|
| `upstream/libpar2` | Public libpar2 contract we link against (Creator, Verifier, Observer, Cancel) | `include/par2/` | P1 |
| `upstream/build` | Upstream CMake; upstream tests removed in the slim fork | `cmake/` | P0 |
| `jni/build` | JNI CMake project: NDK, ABI, 16KB alignment, STL | `jni/` | P1 |
| `jni/bridge` | JNI entry points, single-operation handle, observer bridge, cancel | `jni/bridge/` | P0 |
| `android/shell` | Single Activity, Compose screen, ViewModel for the M1 demo | `android/src/main/kotlin/io/github/llllllllqq/hellopar/shell/` | P1 |
| `android/domain` | Engine contract, events, phases, result models | `android/src/main/kotlin/io/github/llllllllqq/hellopar/domain/` | P0 |
| `android/storage` | App-private demo workspace (M1); real storage lands in M2 | `android/src/main/kotlin/io/github/llllllllqq/hellopar/storage/` | P1 |
| `android/native` | Kotlin JNI declarations, engine adapter, callback marshaling | `android/src/main/kotlin/io/github/llllllllqq/hellopar/native/` | P1 |
| `test/device` | Instrumentation E2E and the fixture that CI pulls back | `android/src/androidTest/` | P1 |
| `build/gradle` | Gradle wrapper, version catalog, Android build config | `gradle/` | P1 |
| `build/ci` | `ci-fast` (knowledge + arm64 APK) and `ci-device` (E2E + cross-check) | `.github/workflows/` | P1 |
| `docs/ai` | AGENTS, module registry, maps, decisions, knowledge scripts | `.agents/` | P1 |

## Not yet registered

These planned modules get a row only when their code exists: `jni/facade`,
`android/ops`, `android/service`, `android/settings`, `android/history`,
`test/host`, `docs/product`, `release/dist`. See `docs/plan/03-knowledge-system.md` for the
target list.
