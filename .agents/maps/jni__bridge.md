# jni/bridge

Verified: 2026-12-05
Evidence: ci-device run https://github.com/llllllllqq/hellopar/actions/runs/47517695123
Covers: jni/bridge/**, android/src/main/kotlin/io/github/llllllllqq/hellopar/native/**

## Responsibility

Translate libpar2's C++ create/verify/repair API into four blocking JNI calls,
forward Par2Observer events to a Kotlin callback, and expose one cancellation
point for the single operation that may run at a time.

## Entry points and key types

- Kotlin `Par2Native`: `create`, `verify`, `repair`, `cancel`, `version`.
- JNI entry points: `nativeCreate`, `nativeVerify`, `nativeRepair`,
  `nativeCancel`, `nativeVersion`.
- `ObserverBridge` implements `par2::Par2Observer` and calls the Kotlin
  `NativeCallback` methods.
- Process-wide `g_creator` / `g_verifier` shared pointers under `g_mutex`;
  `-1` is the "busy" result code.

## Data flow

Kotlin (Dispatchers.IO) calls a native method. The JNI layer constructs the
handle, sets the observer and options, registers the handle globally, runs the
blocking libpar2 call, and unregisters it. libpar2 worker threads call
`ObserverBridge`; each callback attaches to the JVM if needed, invokes the
Kotlin method with UTF-8 byte arrays, clears any Java exception, and detaches.
Cancellation copies the shared pointer under the mutex and calls `Cancel` from
the UI thread.

## Dependencies

- Upstream `libpar2` v2.0.0: `Par2Creator`, `Par2Verifier`, `Par2Observer`,
  `Par2Error`, `Par2Warning`, `Par2SetInfo`, `Par2VerifyResult`.
- JNI and the Kotlin `NativeCallback` interface.
- No Android framework types, so the boundary stays testable through the app.

## Invariants and gotchas

- Exactly one operation may run per process. A second call returns `-1`; the
  UI must serialize operations.
- The observer is declared before the handle, so the handle is destroyed
  first; `SetObserver` requires the observer to outlive the handle.
- Every callback may arrive on a worker thread. Attach/detach is per callback;
  Java exceptions must be cleared and never cross the boundary.
- `AddPar2File` must succeed before `Verify`; a repair does `Verify` first
  because libpar2 requires the scan results.
- `GetVerifyResult` is emitted only after a successful verify/repair scan.
- Strings are UTF-8 byte arrays on the callback path. Path arguments still use
  `GetStringUTFChars`, which is modified UTF-8; non-ASCII paths are a known
  debt for the storage milestone.
- Catch blocks return `eLogicError` without an `onError` callback, so the
  Kotlin layer falls back to a generic message.

## Confirmed bugs / technical debt

- Non-ASCII path arguments are not yet converted from UTF-16 to standard UTF-8.
- A single global operation means no queue; a second job is rejected rather
  than enqueued.
- A C++ exception before the observer exists produces no detailed error event.

## Open questions

- Should the boundary move to `RegisterNatives` with an explicit signature
  table, or stay with `JNIEXPORT` names?
- Is per-callback attach/detach cheap enough at 1000 progress events per phase
  on low-end devices? The API 34 run produced 457 events in 24 seconds without
  a visible problem.
