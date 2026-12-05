# MODULES

Registry of the modules an AI session may touch. Each row is a stable id, a
one-line responsibility, the path that implements it, and its map priority.
Ids are lowercase letters, digits and hyphens; `/` nests a module.

Only list modules that already exist. Add rows when code lands, not before.
`scripts/check_knowledge.py` verifies that every path exists.

| ID | Responsibility | Path | Map |
|---|---|---|---|
| `upstream/libpar2` | Public libpar2 contract we link against (Creator, Verifier, Observer, Cancel) | `include/par2/` | P1 |
| `upstream/build` | Upstream CMake and tests, built unchanged for host verification | `cmake/` | P0 |
| `jni/build` | JNI CMake project: NDK, ABI, 16KB alignment, STL | `jni/` | P1 |
| `jni/bridge` | JNI entry points, version call, observer bridge (later: handles/cancel) | `jni/bridge/` | P0 |
| `android/shell` | Application entry, single Activity, Compose theme | `android/src/main/kotlin/io/github/llllllllqq/hellopar/shell/` | P1 |
| `android/native` | Kotlin JNI declarations and library loading | `android/src/main/kotlin/io/github/llllllllqq/hellopar/native/` | P1 |
| `build/gradle` | Gradle wrapper, version catalog, Android build config | `gradle/` | P1 |
| `build/ci` | GitHub Actions fast lane, artifacts, knowledge gates | `.github/workflows/` | P1 |
| `docs/ai` | AGENTS, module registry, maps, decisions, knowledge scripts | `.agents/` | P1 |

## Not yet registered

These planned modules get a row only when their code exists: `jni/facade`,
`android/domain`, `android/ops`, `android/storage`, `android/service`,
`android/settings`, `android/history`, `test/host`, `test/device`,
`docs/product`, `release/dist`. See `docs/plan/03-knowledge-system.md` for the
target list.
