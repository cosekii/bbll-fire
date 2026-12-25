#!/usr/bin/env python3
"""Every check of docs/KOTLIN-MIGRATION.md.

check.py                    before a push: all of them
check.py quick              before a commit: sources and format
check.py format             fix the format
check.py compare            the same tests on the frozen Java, then on Kotlin
check.py test [CLASS] [-PjavaOnly]
                            unit tests, why they failed, and the lines of Kotlin they missed
"""
import hashlib
import subprocess
import sys
import urllib.request
import xml.etree.ElementTree as ElementTree
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
KTLINT = ROOT / ".gradle-user-home/ktlint-2.0.0"
KTLINT_URL = "https://github.com/ktlint/ktlint/releases/download/2.0.0/ktlint"
KTLINT_SHA256 = "863fb449dff3d682a28eef9d00efec86e7da80228a413a11d235eda7472478e5"


def run(*command):
    if subprocess.run(command, cwd=ROOT).returncode:
        sys.exit("FAILED: " + " ".join(map(str, command)))


def gradle(*arguments):
    run(sys.executable, "tools/run_gradle.py", "--quiet", *arguments)


def ktlint(*arguments):
    if not KTLINT.exists():
        data = urllib.request.urlopen(KTLINT_URL).read()
        if hashlib.sha256(data).hexdigest() != KTLINT_SHA256:
            sys.exit("FAILED: the ktlint download has the wrong checksum")
        KTLINT.parent.mkdir(exist_ok=True)
        KTLINT.write_bytes(data)
        KTLINT.chmod(0o755)
    run(KTLINT, *arguments, "*/src/**/*.kt")


def test(*arguments):
    classes = [a for a in arguments if not a.startswith("-")] or ["*"]
    options = [a for a in arguments if a.startswith("-")]
    filters = [part for name in classes for part in ("--tests", f"*{name}*")]
    command = [sys.executable, "tools/run_gradle.py", "--quiet", ":app:testReleaseUnitTest",
               *filters, ":app:unitTestCoverage", *options]
    results = ROOT / "app/build/test-results/testReleaseUnitTest"
    for old in results.glob("*.xml"):
        old.unlink()
    failed = subprocess.run(command, cwd=ROOT).returncode
    count = 0
    for file in results.glob("*.xml"):
        for case in ElementTree.parse(file).iter("testcase"):
            count += 1
            for failure in case.iter("failure"):
                lines = failure.text.splitlines()
                print(f"\n{case.get('classname')}: {case.get('name')}\n  {lines[0]}")
                print("\n".join("  " + x.strip() for x in lines if "at com.xx.blbl" in x))
    if failed:
        sys.exit(f"FAILED: {count} tests ran")
    report = ROOT / "app/build/reports/jacoco/unitTestCoverage/unitTestCoverage.xml"
    for source in ElementTree.parse(report).iter("sourcefile"):
        lines = source.findall("line")
        missed = [int(line.get("nr")) for line in lines if line.get("ci") == "0"]
        starts = [n for n in missed if n - 1 not in missed]
        ends = [n for n in missed if n + 1 not in missed]
        if source.get("name").endswith(".kt") and lines:
            covered = 100 * (len(lines) - len(missed)) // len(lines)
            print(f"{covered:3}% {source.get('name')}", *(f"{a}-{b}" for a, b in zip(starts, ends)))
    print(f"{count} tests passed")


def main(mode="all", *arguments):
    if mode not in ("all", "quick", "format", "compare", "test") or arguments and mode != "test":
        sys.exit(__doc__)
    if mode == "test":
        return test(*arguments)
    if mode == "format":
        ktlint("--format")
    elif mode == "compare":
        gradle(":app:testReleaseUnitTest", "-PjavaOnly")
        gradle(":app:testReleaseUnitTest")
    else:
        run(sys.executable, "tools/check_sources.py")
        ktlint()
        if mode == "all":
            gradle(":app:unitTestCoverageVerification", ":app:lintRelease", ":app:assembleRelease")
    print("checks passed:", mode)


if __name__ == "__main__":
    main(*sys.argv[1:])
