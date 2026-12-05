#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Validate the repository's AI knowledge layer.

Stdlib only. Run from the repository root or from CI.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

MODULES = ROOT / ".agents" / "MODULES.md"
MAPS = ROOT / ".agents" / "maps"
DECISIONS = ROOT / ".agents" / "decisions"

AGENTS_REQUIRED = ("## Before editing", "## After editing", "## Facts")
MAP_HEADINGS = (
    "## Responsibility",
    "## Entry points and key types",
    "## Data flow",
    "## Dependencies",
    "## Invariants and gotchas",
    "## Confirmed bugs / technical debt",
    "## Open questions",
)
MAP_MAX_BYTES = 30 * 1024
MAP_MAX_LINES = 500
MODULE_ID_RE = re.compile(r"^[a-z0-9-]+(?:/[a-z0-9-]+)*$")
LINE_REF_RE = re.compile(
    r"\b[A-Za-z0-9_./-]+\.(?:c|cc|cpp|h|hpp|kt|kts|java|md|xml|gradle|py):\d+"
)
MODULE_ROW_RE = re.compile(
    r"^\|\s*`([^`]+)`\s*\|\s*([^|]+?)\s*\|\s*`([^`]+)`\s*\|\s*([^|]+?)\s*\|\s*$"
)
DECISION_ID_RE = re.compile(r"^##\s+(D\d+)\b")
SOURCE_SUFFIXES = {".kt", ".kts", ".cpp", ".cc", ".h", ".hpp"}
SOURCE_ROOTS = (
    ROOT / "android" / "src",
    ROOT / "jni",
)
SPDX = "SPDX-License-Identifier: GPL-2.0-or-later"

errors: list[str] = []


def err(message: str) -> None:
    errors.append(message)


def check_agents() -> None:
    path = ROOT / "AGENTS.md"
    if not path.is_file():
        err("AGENTS.md is missing")
        return
    text = path.read_text(encoding="utf-8")
    lines = text.count("\n") + (0 if text.endswith("\n") else 1)
    if lines > 60:
        err(f"AGENTS.md has {lines} lines; limit is 60")
    for heading in AGENTS_REQUIRED:
        if heading not in text:
            err(f"AGENTS.md is missing required section: {heading}")


def check_modules() -> None:
    if not MODULES.is_file():
        err(".agents/MODULES.md is missing")
        return
    seen: set[str] = set()
    for lineno, line in enumerate(MODULES.read_text(encoding="utf-8").splitlines(), 1):
        match = MODULE_ROW_RE.match(line)
        if not match:
            continue
        module_id, _responsibility, rel_path, _priority = match.groups()
        if not MODULE_ID_RE.match(module_id):
            err(f"MODULES.md:{lineno}: invalid module id {module_id!r}")
            continue
        if module_id in seen:
            err(f"MODULES.md:{lineno}: duplicate module id {module_id!r}")
        seen.add(module_id)
        path = (ROOT / rel_path).resolve()
        try:
            path.relative_to(ROOT.resolve())
        except ValueError:
            err(f"MODULES.md:{lineno}: path escapes the repository: {rel_path}")
            continue
        if not path.exists():
            err(f"MODULES.md:{lineno}: path does not exist: {rel_path}")
    if not seen:
        err("MODULES.md has no module rows")


def check_maps() -> None:
    if not MAPS.is_dir():
        err(".agents/maps/ is missing")
        return
    for path in sorted(MAPS.glob("*.md")):
        if path.name.startswith("_"):
            continue
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT)
        size = len(text.encode("utf-8"))
        if size > MAP_MAX_BYTES:
            err(f"{rel}: {size} bytes; limit is {MAP_MAX_BYTES}")
        lines = text.count("\n") + 1
        if lines > MAP_MAX_LINES:
            err(f"{rel}: {lines} lines; limit is {MAP_MAX_LINES}")
        for heading in MAP_HEADINGS:
            if heading not in text:
                err(f"{rel}: missing heading {heading!r}")
        for field in ("Verified:", "Evidence:", "Covers:"):
            if field not in text:
                err(f"{rel}: missing metadata {field!r}")
        if LINE_REF_RE.search(text):
            err(f"{rel}: contains a path:line reference; keep evidence out of maps")


def check_decisions() -> None:
    if not DECISIONS.is_dir():
        err(".agents/decisions/ is missing")
        return
    seen: set[str] = set()
    for path in sorted(DECISIONS.glob("*.md")):
        if path.name.lower() == "readme.md":
            continue
        text = path.read_text(encoding="utf-8")
        rel = path.relative_to(ROOT)
        ids = DECISION_ID_RE.findall(text)
        if not ids:
            err(f"{rel}: no '## D<n>' decision headings")
        for did in ids:
            if did in seen:
                err(f"{rel}: duplicate decision id {did}")
            seen.add(did)
        for field in ("Why:", "Alternatives:", "Chosen:", "Tradeoffs:", "Risks:"):
            if field not in text:
                err(f"{rel}: missing field {field!r}")


def check_spdx() -> None:
    for root in SOURCE_ROOTS:
        if not root.is_dir():
            continue
        for path in root.rglob("*"):
            if path.suffix not in SOURCE_SUFFIXES or not path.is_file():
                continue
            if "build" in path.parts or ".cxx" in path.parts:
                continue
            head = path.read_text(encoding="utf-8", errors="replace")[:400]
            if SPDX not in head:
                err(f"{path.relative_to(ROOT)}: missing {SPDX}")


def main() -> int:
    check_agents()
    check_modules()
    check_maps()
    check_decisions()
    check_spdx()
    if errors:
        print("knowledge check failed:", file=sys.stderr)
        for item in errors:
            print(f"  - {item}", file=sys.stderr)
        return 1
    print("knowledge check passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
