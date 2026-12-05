# Decisions

This directory holds distilled decision snapshots, one file per module. The
source of truth is git history: search for commits whose body contains
`MODULE: <module-id>`. Snapshot files are derived views; never edit history.

## Format

```markdown
# <module-id> — decisions

## D1 · <short title>

Status: active | superseded
Supersedes: D0 (optional)
Why: ...
Alternatives: ...
Chosen: ...
Tradeoffs: ...
Risks: ...
Evidence: commit <sha>, CI run <url>
```

- `D` ids are stable and never renumbered.
- Replacing a decision adds a new id and `Supersedes:`; it does not rewrite the
  old entry.
- Keep the active set under ~30 entries; when it grows, add a one-line
  `Constraint index` at the top and compress older entries, linking back to
  `git show <sha>:<path>`.

Do not put a decision here before it has a commit with the structured block.
