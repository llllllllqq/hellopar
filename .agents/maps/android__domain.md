# android/domain

Verified: 2026-12-05
Evidence: ci-device run https://github.com/llllllllqq/hellopar/actions/runs/47517695123
Covers: android/src/main/kotlin/io/github/llllllllqq/hellopar/domain/**, android/src/main/kotlin/io/github/llllllllqq/hellopar/native/**

## Responsibility

Define the UI-facing engine contract and translate JNI result codes and
observer callbacks into immutable requests, events and outcomes. The UI never
sees libpar2 types or raw JNI codes.

## Entry points and key types

- `Par2Engine`: `create`, `verify`, `repair`, `cancel`.
- Requests: `CreateRequest`, `VerifyRequest`, `RepairRequest`.
- `EngineEvent`: `SetInfo`, `Progress`, `FileStarted`, `FileDone`, `Verified`,
  `BackupFile`, `Warning`, `Error`, `Detail`.
- `Phase`: the eight libpar2 phases plus `UNKNOWN`.
- `OpResult`: `Success`, `NeedsRepair`, `Failure`, `Cancelled`.
- `VerifySummary`: complete/renamed/damaged/missing counts and block counts.

## Data flow

`NativePar2Engine` runs each blocking call on `Dispatchers.IO`, constructs an
`EventCallback`, forwards events to the caller, and maps the native result:
`0` success, `1` needs repair, `9` cancelled, `-1` busy, other values failure.
The callback keeps the last error and the last `VerifySummary` in volatile
fields so the final `OpResult` can explain a non-zero code. The demo
`MainViewModel` turns events into progress, a bounded log and summary text.

## Dependencies

- `android/native` for the JNI declarations and `NativePar2Engine`.
- Kotlin coroutines and `StateFlow` for dispatching events.
- No Android framework types; the contract is unit-testable.

## Invariants and gotchas

- `Phase` codes must stay aligned with `par2::Phase`; an unknown code becomes
  `UNKNOWN` rather than crashing.
- `NeedsRepair` is the normal result of a verify that found damage, not a
  failure. Only codes other than 0/1/9 are failures.
- Callback methods may run on any worker thread; implementations must not
  assume the main thread.
- The last error/summary fields are volatile because callbacks and the final
  result mapping run on different threads.
- A `NeedsRepair` without a summary uses a zeroed summary, which is only
  possible if the native layer never emitted `onVerifyResult`.
- The ViewModel caps its log at 200 lines and ignores `Detail` at verbosity 0.

## Confirmed bugs / technical debt

- Error messages are English/technical and not localized.
- `OpResult` carries an `Int` code; a sealed error enum would make the UI
  mapping exhaustive.
- A verify that is not repairable still arrives as `Failure`, which the UI
  presents like an I/O error; M3 should distinguish "damaged but unrepairable".

## Open questions

- Should `NeedsRepair` include the missing-block list, so the UI can say which
  volumes are needed?
- Should requests carry thread/memory limits per operation, or should the
  settings module own a single engine configuration?
