#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Guard the fork's additive-only rule, with the documented slim deletions.

Usage: check_upstream_diff.py [upstream-ref] [head-ref]

Compares the merge-base of upstream and head with head, so upstream commits
that are merely absent from our branch do not count as our changes.
"""

from __future__ import annotations

import subprocess
import sys

ALLOWED_EXACT = {
    "AGENTS.md",
    "README.md",
    "NOTICE",
    ".gitignore",
    "gradlew",
    "gradlew.bat",
    "settings.gradle.kts",
    "build.gradle.kts",
    "gradle.properties",
}
ALLOWED_PREFIXES = (
    ".agents/",
    "android/",
    "jni/",
    "patches/",
    "scripts/",
    "docs/",
    "gradle/",
    "metadata/",
    ".github/workflows/",
)
# The slim fork deliberately changes or removes these. Everything else under
# src/, include/, cmake/ and libs/ remains upstream and read-only.
ALLOWED_MODIFIED = {
    "CMakeLists.txt",
    "README.md",
}
ALLOWED_DELETED = {
    "AUTHORS",
    "ChangeLog",
    "ROADMAP",
    "valgrind.supp",
    "CMakePresets.json",
    "ANDROID.md",
    ".github/dependabot.yml",
}
ALLOWED_DELETED_PREFIXES = (
    "tests/",
    "man/",
    "build/",
    "cmake/toolchains/",
    ".github/workflows/build-",
)
FORBIDDEN_PREFIXES = (
    "src/",
    "include/",
    "cmake/",
    "libs/",
)
FORBIDDEN_EXACT = {"COPYING"}


def git(*args: str) -> str:
    return subprocess.run(
        ["git", *args], check=True, capture_output=True, text=True
    ).stdout


def main() -> int:
    upstream = sys.argv[1] if len(sys.argv) > 1 else "upstream/master"
    head = sys.argv[2] if len(sys.argv) > 2 else "HEAD"
    try:
        base = git("merge-base", upstream, head).strip()
    except subprocess.CalledProcessError:
        print(
            f"cannot find merge-base of {upstream} and {head}; "
            "fetch upstream first (git fetch upstream)",
            file=sys.stderr,
        )
        return 2

    forbidden: list[str] = []
    changed = 0
    for line in git("diff", "--name-status", base, head).splitlines():
        if not line.strip():
            continue
        changed += 1
        status, _, name = line.partition("\t")
        if not name:
            continue
        code = status[0]
        if code == "D":
            if name in ALLOWED_DELETED or name.startswith(ALLOWED_DELETED_PREFIXES):
                continue
        if name in ALLOWED_MODIFIED:
            continue
        if name in ALLOWED_EXACT or name.startswith(ALLOWED_PREFIXES):
            continue
        if name in FORBIDDEN_EXACT or name.startswith(FORBIDDEN_PREFIXES):
            forbidden.append(name)
            continue
        forbidden.append(name)

    if forbidden:
        print("upstream diff guard failed; these paths are not ours:", file=sys.stderr)
        for name in forbidden:
            print(f"  - {name}", file=sys.stderr)
        print(
            "\nKeep src/, include/, cmake/ and libs/ read-only; put app code "
            "under android/, jni/, scripts/, docs/ or .agents/.",
            file=sys.stderr,
        )
        return 1

    print(f"upstream diff guard passed ({changed} changed path(s))")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
