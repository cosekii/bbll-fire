"""Checks the rules marked in CONTRIBUTING.md. Exits with 1 and lists the lines that break them."""
import re
import subprocess
import sys
from pathlib import Path

MAX_LINES = 500
CODE_MAP = "docs/CODE-MAP.md"
NOT_CLASSES = {"BLBL", "BBLL", "BBLLDiag", "BBLLPlayback", "BBLLCast", "AndroidRuntime", "System",
               "RequestedVideo"}
BANNED = {
    r"!!": "handle the missing value instead of !!",
    r"object : TypeToken<": "use TypeToken.getParameterized; the release build drops this type",
    r"\bGlobalScope\b": "use the scope of the video or the screen",
}

TEXT_SIZES = {"23", "26", "30", "35", "40"}


def layout(path, text):
    for size in re.findall(r'textSize="@dimen/px(\d+)"', text):
        if size not in TEXT_SIZES:
            yield f"{path}: text of px{size}, use one of {', '.join(sorted(TEXT_SIZES))}"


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
    known = {Path(f).stem for f in files if f.endswith(".kt")}
    for name in sorted(set(re.findall(r"`([A-Z]\w+)(?:\.\w+)?`", text)) - known - NOT_CLASSES):
        yield f"{CODE_MAP}: there is no class {name}"


def self_test():
    assert len(list(kotlin("a.kt", "a!!.b\nGlobalScope.launch {}\nobject : TypeToken<A>() {}"))) == 3
    assert not list(kotlin("a.kt", 'print("no!!") // or!!\na!!.b // allow: checked above\na != b'))
    assert len(list(kotlin("a.kt", "a\n" * (MAX_LINES + 1)))) == 1
    assert len(list(layout("a.xml", 'textSize="@dimen/px31" textSize="@dimen/px30"'))) == 1
    assert len(list(code_map("`Here.run` `Gone` `gone`", ["a/Here.kt"]))) == 1


def main():
    self_test()
    git = lambda *args: subprocess.run(
        ["git", *args], check=True, capture_output=True, text=True).stdout
    problems = []
    files = git("ls-files", "--cached", "--others", "--exclude-standard").splitlines()
    for name in files:
        if name.endswith(".java") and Path(name).is_file():
            problems.append(f"{name}: write Kotlin instead of Java")
        if name.endswith((".kt", ".kts")) and Path(name).is_file():
            problems += kotlin(name, Path(name).read_text())
        if "/res/layout" in name and Path(name).is_file():
            problems += layout(name, Path(name).read_text())
    problems += code_map(Path(CODE_MAP).read_text(), filter(lambda f: Path(f).is_file(), files))
    print("\n".join(problems) or "sources ok")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
