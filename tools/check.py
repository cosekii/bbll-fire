#!/usr/bin/env python3
"""Every check of docs/DEVELOPMENT.md.

check.py                    before a push: all of them
check.py quick              before a commit: sources and format
check.py format             fix the format
check.py test [CLASS]       unit tests, why they failed, and the lines they missed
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
RESULTS = ROOT / "app/build/test-results/testReleaseUnitTest"
KTLINT_SHA256 = "863fb449dff3d682a28eef9d00efec86e7da80228a413a11d235eda7472478e5"


def print_failures():
    """Say why unit tests failed, and count them all."""
    count = 0
    for file in RESULTS.glob("*.xml"):
        for case in ElementTree.parse(file).iter("testcase"):
            count += 1
            for failure in case.iter("failure"):
                lines = failure.text.splitlines()
                print(f"\n{case.get('classname')}: {case.get('name')}\n  {lines[0]}")
                print("\n".join("  " + x.strip() for x in lines if "at com.xx.blbl" in x))
    return count


def run(*command):
    if subprocess.run(command, cwd=ROOT).returncode:
        print_failures()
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
    filters = [part for name in arguments or ["*"] for part in ("--tests", f"*{name}*")]
    command = [sys.executable, "tools/run_gradle.py", "--quiet", ":app:testReleaseUnitTest",
               *filters, ":app:unitTestCoverage"]
    for old in RESULTS.glob("*.xml"):
        old.unlink()
    failed = subprocess.run(command, cwd=ROOT).returncode
    count = print_failures()
    if failed:
        sys.exit(f"FAILED: {count} tests ran")
    report = ROOT / "app/build/reports/jacoco/unitTestCoverage/unitTestCoverage.xml"
    for source in ElementTree.parse(report).iter("sourcefile"):
        lines = source.findall("line")
        missed = [int(line.get("nr")) for line in lines if line.get("ci") == "0"]
        starts = [n for n in missed if n - 1 not in missed]
        ends = [n for n in missed if n + 1 not in missed]
        if lines:
            covered = 100 * (len(lines) - len(missed)) // len(lines)
            print(f"{covered:3}% {source.get('name')}", *(f"{a}-{b}" for a, b in zip(starts, ends)))
    print(f"{count} tests passed")


def main(mode="all", *arguments):
    if mode not in ("all", "quick", "format", "test") or arguments and mode != "test":
        sys.exit(__doc__)
    if mode == "test":
        return test(*arguments)
    if mode == "format":
        ktlint("--format")
    else:
        run(sys.executable, "tools/check_sources.py")
        run(sys.executable, "-m", "doctest", "tools/telemetry.py")
        run(sys.executable, "tools/test_check_journey.py")
        ktlint()
        if mode == "all":
            cast = subprocess.Popen([sys.executable, "tools/test_check_cast.py"], cwd=ROOT)
            gradle(":app:unitTestCoverageVerification", ":app:lintRelease", ":app:assembleRelease")
            if cast.wait():
                sys.exit("FAILED: tools/test_check_cast.py")
    print("checks passed:", mode)


if __name__ == "__main__":
    main(*sys.argv[1:])
