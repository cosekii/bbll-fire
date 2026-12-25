"""Checks the rules marked in docs/KOTLIN-MIGRATION.md. Exits with 1 and lists the lines that break them."""
import re
import subprocess
import sys
from pathlib import Path

FROZEN = "v0.3.8"
MAX_LINES = 500
CODE_MAP = "docs/CODE-MAP.md"
NOT_CLASSES = {"BLBL", "BBLL", "BBLLDiag", "BBLLPlayback", "BBLLCast", "AndroidRuntime", "System",
               "RequestedVideo"}
BANNED = {
    r"!!": "handle the missing value instead of !!",
    r"\bGlobalScope\b": "use the scope of the video or the screen",
}


def frozen_java(changes):
    """`git diff --name-status` lines: Java may only move, unchanged, to src/replaced/."""
    for line in changes.splitlines():
        status, *paths = line.split("\t")
        replaced = status == "R100" and paths[1] in (
            paths[0].replace("/src/main/", "/src/replaced/"),
            paths[0].replace("/src/test/java/", "/src/replaced/test/"))
        if any("/src/" in p and p.endswith(".java") for p in paths) and not replaced:
            yield f"{paths[-1]}: Java is frozen at {FROZEN}, write Kotlin instead"


def kotlin(path, text):
    lines = text.splitlines()
    if len(lines) > MAX_LINES:
        yield f"{path}: {len(lines)} lines, at most {MAX_LINES}"
    for number, line in enumerate(lines, 1):
        if "// allow: " in line:
            continue
        code = re.sub(r'"(\\.|[^"\\])*"|//.*', "", line)
        for pattern, advice in BANNED.items():
            if re.search(pattern, code):
                yield f"{path}:{number}: {advice}"


def code_map(text, files):
    """Every class that the code map names in backticks must exist."""
    known = {Path(f).stem for f in files if f.endswith((".kt", ".java")) and "/replaced/" not in f}
    for name in sorted(set(re.findall(r"`([A-Z]\w+)(?:\.\w+)?`", text)) - known - NOT_CLASSES):
        yield f"{CODE_MAP}: there is no class {name}"


def self_test():
    assert not list(frozen_java("R100\ta/src/main/java/B.java\ta/src/replaced/java/B.java\nA\ta/B.kt"))
    assert not list(frozen_java("R100\ta/src/test/java/B.java\ta/src/replaced/test/B.java"))
    assert len(list(frozen_java(
        "D\ta/src/A.java\nM\ta/src/B.java\nA\ta/src/C.java\nR100\ta/src/D.java\ta/src/E.java\n"
        "R099\ta/src/main/java/F.java\ta/src/replaced/java/F.java"))) == 5
    assert len(list(kotlin("a.kt", "a!!.b\nGlobalScope.launch {}"))) == 2
    assert not list(kotlin("a.kt", 'print("no!!") // or!!\na!!.b // allow: checked above\na != b'))
    assert len(list(kotlin("a.kt", "a\n" * (MAX_LINES + 1)))) == 1
    assert len(list(code_map("`Here.run` `Gone` `Old` `gone`", ["a/Here.kt", "src/replaced/Old.java"]))) == 2


def main():
    self_test()
    git = lambda *args: subprocess.run(
        ["git", *args], check=True, capture_output=True, text=True).stdout
    problems = list(frozen_java(git("diff", "--name-status", FROZEN)))
    files = git("ls-files", "--cached", "--others", "--exclude-standard").splitlines()
    problems += frozen_java("\n".join(
        "A\t" + f for f in git("ls-files", "--others", "--exclude-standard").splitlines()))
    for name in files:
        if name.endswith((".kt", ".kts")) and Path(name).is_file():
            problems += kotlin(name, Path(name).read_text())
    problems += code_map(Path(CODE_MAP).read_text(), filter(lambda f: Path(f).is_file(), files))
    print("\n".join(problems) or "sources ok")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
