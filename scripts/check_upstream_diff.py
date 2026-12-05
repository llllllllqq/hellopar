#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Guard the fork's additive-only rule.

Usage: check_upstream_diff.py [upstream-ref] [head-ref]

Compares the merge-base of upstream and head with head, so upstream commits
that are merely absent from our branch do not count as our changes.
"""

from __future__ import annotations

import subprocess
import sys

ALLOWED_EXACT = {
    "AGENTS.md",
    "ANDROID.md",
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
FORBIDDEN_PREFIXES = (
    "src/",
    "include/",
    "cmake/",
    "libs/",
    "man/",
    "tests/",
)
FORBIDDEN_EXACT = {"CMakeLists.txt", "README.md", "COPYING"}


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

    changed = [
        line
        for line in git("diff", "--name-only", base, head).splitlines()
        if line.strip()
    ]
    forbidden: list[str] = []
    for name in changed:
        if name in FORBIDDEN_EXACT or name.startswith(FORBIDDEN_PREFIXES):
            forbidden.append(name)
            continue
        if name in ALLOWED_EXACT or name.startswith(ALLOWED_PREFIXES):
            continue
        forbidden.append(name)

    if forbidden:
        print("upstream diff guard failed; these paths are not ours:", file=sys.stderr)
        for name in forbidden:
            print(f"  - {name}", file=sys.stderr)
        print(
            "\nMove the change under android/, jni/, scripts/, docs/, .agents/, "
            "or add a documented patch under patches/.",
            file=sys.stderr,
        )
        return 1

    print(f"upstream diff guard passed ({len(changed)} changed path(s))")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
