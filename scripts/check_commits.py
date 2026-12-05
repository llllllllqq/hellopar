#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Check structured decision blocks on non-trivial commits.

Usage: check_commits.py <base-sha> [head-sha]

A commit is exempt when its subject contains [trivial], when it only touches
documentation, or when it is a merge. Everything else with more than five
changed lines must carry the decision fields in its message.
"""

from __future__ import annotations

import re
import subprocess
import sys

FIELDS = (
    "MODULE:",
    "WHY:",
    "ALTERNATIVES:",
    "CHOSEN:",
    "TRADEOFFS:",
    "RISKS:",
    "TESTS:",
)
DOC_PREFIXES = ("docs/", ".agents/")
SECRET_PATTERNS = (
    re.compile(r"BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY"),
    re.compile(r"(?i)\b(password|passwd|token|secret)\s*=\s*\S+"),
)


def git(*args: str) -> str:
    return subprocess.run(
        ["git", *args], check=True, capture_output=True, text=True
    ).stdout


def is_docs_only(files: list[str]) -> bool:
    for name in files:
        if name.startswith(DOC_PREFIXES):
            continue
        if name.endswith((".md", ".txt")):
            continue
        return False
    return True


def commit_lines(sha: str) -> int:
    numstat = git("show", "--format=", "--numstat", sha)
    total = 0
    for line in numstat.splitlines():
        parts = line.split("\t")
        if len(parts) != 3:
            continue
        added, deleted = parts[0], parts[1]
        if added.isdigit():
            total += int(added)
        if deleted.isdigit():
            total += int(deleted)
    return total


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: check_commits.py <base-sha> [head-sha]", file=sys.stderr)
        return 2
    base = sys.argv[1]
    head = sys.argv[2] if len(sys.argv) > 2 else "HEAD"
    if not base or set(base) == {"0"}:
        print("no base commit; skipping commit check")
        return 0

    try:
        shas = git("rev-list", "--reverse", f"{base}..{head}").split()
    except subprocess.CalledProcessError:
        print(f"cannot resolve range {base}..{head}; skipping", file=sys.stderr)
        return 0

    problems: list[str] = []
    for sha in shas:
        subject = git("show", "-s", "--format=%s", sha).strip()
        body = git("show", "-s", "--format=%B", sha)
        parents = git("show", "-s", "--format=%P", sha).split()
        if len(parents) > 1:
            continue
        if "[trivial]" in subject.lower():
            continue
        files = [line for line in git("show", "--format=", "--name-only", sha).splitlines() if line]
        if is_docs_only(files):
            continue
        if commit_lines(sha) <= 5:
            continue
        missing = [field for field in FIELDS if field not in body]
        if missing:
            problems.append(f"{sha[:8]} {subject}: missing {', '.join(missing)}")
        for pattern in SECRET_PATTERNS:
            if pattern.search(body):
                problems.append(f"{sha[:8]} {subject}: possible secret in commit message")

    if problems:
        print("commit check failed:", file=sys.stderr)
        for item in problems:
            print(f"  - {item}", file=sys.stderr)
        print(
            "\nAdd the decision block, or use [trivial] for a genuinely trivial change.",
            file=sys.stderr,
        )
        return 1
    print(f"commit check passed for {len(shas)} commit(s)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
