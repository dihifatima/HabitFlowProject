"""Measure Sonar-style line/branch coverage, including the production Git diff."""

import argparse
import re
import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SOURCE = "backend/src/main/java/"
HUNK = re.compile(r"^@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@")


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True, encoding="utf-8")


def changed_lines(base):
    diff = git("diff", "--no-ext-diff", "--no-renames", "--no-color", "-U0",
               base, "--", SOURCE)
    changed = {}
    path = None
    for row in diff.splitlines():
        if row.startswith("+++ "):
            path = row[6:].removeprefix(SOURCE) if row.startswith("+++ b/") else None
        elif match := HUNK.match(row):
            if path and path.endswith(".java"):
                start = int(match[1])
                count = int(match[2]) if match[2] is not None else 1
                changed.setdefault(path, set()).update(range(start, start + count))
    for path in git("ls-files", "--others", "--exclude-standard", "--", SOURCE).splitlines():
        if path.endswith(".java"):
            changed[path.removeprefix(SOURCE)] = range(
                1, len((ROOT / path).read_text(encoding="utf-8").splitlines()) + 1
            )
    return changed


def summarize(report, changed=None):
    lines = covered_lines = branches = covered_branches = 0
    for package in report.findall("package"):
        for file in package.findall("sourcefile"):
            path = f"{package.get('name')}/{file.get('name')}"
            selected = changed.get(path, ()) if changed is not None else None
            for line in file.findall("line"):
                if selected is not None and int(line.get("nr")) not in selected:
                    continue
                miss, hit, branch_miss, branch_hit = (int(line.get(key)) for key in ("mi", "ci", "mb", "cb"))
                lines += int(miss + hit > 0)
                covered_lines += int(hit > 0)
                branches += branch_miss + branch_hit
                covered_branches += branch_hit
    total = lines + branches
    if not total:
        raise ValueError("No executable line or branch found in the selected scope")
    return lines, covered_lines, branches, covered_branches


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="origin/main")
    parser.add_argument("--report", type=Path, default=ROOT / "backend/target/site/jacoco/jacoco.xml")
    args = parser.parse_args()
    report = ET.parse(args.report).getroot()
    for scope, changed in (("global", None), ("diff", changed_lines(args.base))):
        lines, line_hit, branches, branch_hit = summarize(report, changed)
        print(f"{scope}: {(line_hit + branch_hit) / (lines + branches):.2%}"
              f" ({line_hit}/{lines} lines, {branch_hit}/{branches} branches)")


if __name__ == "__main__":
    main()
