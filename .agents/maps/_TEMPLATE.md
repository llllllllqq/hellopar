# Module map template

Copy to `.agents/maps/<module-id>.md`, replacing `/` with `__` in the file
name (for example `jni__bridge.md`). Delete this file from the copy.

```markdown
# <module-id>

Verified: YYYY-MM-DD
Evidence: CI run <url> / commit <sha>
Covers: <glob>[, <glob>]

## Responsibility

One sentence: what this module is responsible for.

## Entry points and key types

- Public entry points
- Key types

## Data flow

How data moves through the module, in a few lines.

## Dependencies

Other modules and upstream APIs this one relies on.

## Invariants and gotchas

Things that break if changed; no `path:line` references.

## Confirmed bugs / technical debt

- None, or: symptom / impact / workaround.

## Open questions

- Unverified claims and the cheapest check that would settle them.
```

Rules: describe today, not plans; no `path:line`; keep the file under 30 KB
and 500 lines; always fill `Verified`, `Evidence` and `Covers`.
