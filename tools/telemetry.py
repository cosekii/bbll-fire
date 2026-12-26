#!/usr/bin/env python3
"""How the app performs on a device in daily use. The data stays on the device and this computer.

telemetry.py on             start recording, also after a restart of the device
telemetry.py off            stop recording
telemetry.py report [FILE]  copy the record from the device, or read FILE, and sum it up

Several devices: set ANDROID_SERIAL. Turning it on or off closes the app.
"""
import re
import subprocess
import sys
from collections import Counter, defaultdict
from pathlib import Path

PACKAGE = "io.github.cosekii.bbllfire"
LOG = f"/sdcard/Android/media/{PACKAGE}/telemetry.log"
COPIES = Path(__file__).resolve().parent.parent / "app/build/telemetry"


def adb(*arguments, check=True):
    done = subprocess.run(["adb", *arguments], stdin=subprocess.DEVNULL, capture_output=True,
                          text=True, timeout=60)
    if check and done.returncode:
        sys.exit(f"adb {' '.join(arguments)} failed:\n{done.stderr or done.stdout}")
    return done.stdout


def switch(level):
    adb("shell", f"setprop persist.log.tag.BBLLTrace '{level}'")
    adb("shell", "am", "force-stop", PACKAGE)


def pull():
    """The full file before the current one."""
    COPIES.mkdir(parents=True, exist_ok=True)
    text = ""
    for name in (LOG + ".old", LOG):
        target = COPIES / Path(name).name
        target.unlink(missing_ok=True)
        adb("pull", name, str(target), check=False)
        if target.exists():
            text += target.read_text(errors="replace")
    return text or sys.exit(f"No record on the device. Run {sys.argv[0]} on, then use the app.")


def median(values):
    return sorted(values)[len(values) // 2]


def sessions(text):
    """The events of each version on each device, in the order they first ran."""
    found = defaultdict(list)
    app = before = "no start of the app in the record"
    for line in text.splitlines():
        stamp, _, event = line.partition(" ")
        if not stamp.isdigit():
            continue
        if event.startswith("app "):
            known = re.fullmatch(r"app version=(\S+) model=(.*) sdk=(\d+)", event)
            name = "version {}, {}, SDK {}".format(*known.groups()) if known else "unknown version"
            before, app = app if found else name, name
        found[before if event.startswith("exit ") else app].append((int(stamp), event))
    return found or {app: []}


def report(text):
    """
    >>> print(report('''1000 app version=1 model=TV sdk=30
    ... 1900 start ms=900
    ... 6000 frames page=HomeFragment n=200 slow=20 p50=9.0 max=80.0
    ... 7000 memory pss=2048
    ... 8000 state=buffering position=0 bufferedMs=0
    ... 9500 first frame position=0
    ... 9500 state=ready position=0 bufferedMs=900
    ... 20000 state=buffering position=10000 bufferedMs=0
    ... 23000 state=ready position=10000 bufferedMs=900
    ... 24000 dropped frames=3 in ms=500
    ... 25000 exit reason=3 status=0 pss=1'''))
    version 1, TV, SDK 30
    starts: 1, median 900 ms, slowest 900 ms
    memory: median 2 MB, most 2 MB
    first pictures: 1, median 1.5 s, slowest 1.5 s
    stalls: 1, 3.0 s in all, longest 3.0 s
    dropped video frames: 3
    ended by: low memory 1
    page                         frames   slow  worst ms
    HomeFragment                    200  10.0%        80

    Versions and devices stay apart. The app writes why it ended at its next start, so the reason
    counts for the version before. A line cut short is left out.

    >>> print(report('''500 memory pss=1024
    ... 1000 app version=A model=TV sdk=30
    ... 1010 exit reason=4 status=0 pss=1
    ... 1100 start ms=100
    ... 1200 state=buffering position=0 bufferedMs=0
    ... 2000 app version=B model=TV sdk=30
    ... 2010 exit reason=3 status=0 pss=1
    ... 2900 start ms=900
    ... 3000 app version=A model=TV sdk=30
    ... 3300 start ms=300
    ... 3400 first frame position=0
    ... 3500 frames page=HomeFragment n=20
    ... 4000 app version=A model=Box sdk=34
    ... 5000 app vers'''))
    no start of the app in the record
    memory: median 1 MB, most 1 MB
    dropped video frames: 0
    ended by: crash 1
    <BLANKLINE>
    version A, TV, SDK 30
    starts: 2, median 300 ms, slowest 300 ms
    dropped video frames: 0
    ended by: low memory 1
    unreadable lines: 1
    <BLANKLINE>
    version B, TV, SDK 30
    starts: 1, median 900 ms, slowest 900 ms
    dropped video frames: 0
    <BLANKLINE>
    version A, Box, SDK 34
    dropped video frames: 0
    <BLANKLINE>
    unknown version
    dropped video frames: 0
    """
    return "\n\n".join(summary(app, events) for app, events in sessions(text).items())


def summary(app, events):
    waiting, playing, unreadable = None, False, 0
    starts, memory, first, stalls = [], [], [], []
    dropped, ends, errors = 0, Counter(), Counter()
    pages = defaultdict(lambda: [0, 0, 0.0])
    for now, event in events:
        field = dict(re.findall(r"(\w+)=(\S*)", event))
        try:
            if event.startswith("app "):
                waiting, playing = None, False
            elif event.startswith("start "):
                starts.append(int(field["ms"]))
            elif event.startswith("memory "):
                memory.append(int(field["pss"]) // 1024)
            elif event.startswith("frames "):
                count, slow, worst = int(field["n"]), int(field["slow"]), float(field["max"])
                page = pages[field["page"] or "?"]
                page[:] = page[0] + count, page[1] + slow, max(page[2], worst)
            elif event.startswith("first frame"):
                if waiting and not playing:
                    first.append(now - waiting)
                waiting, playing = None, True
            elif event.startswith("state=buffering"):
                waiting = waiting or now
            elif event.startswith("state=ready"):
                if waiting and playing:
                    stalls.append(now - waiting)
                    waiting = None
            elif event.startswith(("state=idle", "state=ended")):
                waiting, playing = None, False
            elif event.startswith("dropped "):
                dropped += int(field["frames"])
            elif event.startswith("exit "):
                ends[EXITS.get(field["reason"], "reason " + field["reason"])] += 1
            elif event.startswith(("crash ", "player error ", "load error ")):
                errors[re.sub(r"(position|length)=\S+ ?", "", event)[:150]] += 1
        except (KeyError, ValueError):
            unreadable += 1
    out = [app]
    if starts:
        out.append(f"starts: {len(starts)}, median {median(starts)} ms, slowest {max(starts)} ms")
    if memory:
        out.append(f"memory: median {median(memory)} MB, most {max(memory)} MB")
    if first:
        out.append(f"first pictures: {len(first)}, median {median(first) / 1000:.1f} s, "
                   f"slowest {max(first) / 1000:.1f} s")
    if stalls:
        out.append(f"stalls: {len(stalls)}, {sum(stalls) / 1000:.1f} s in all, "
                   f"longest {max(stalls) / 1000:.1f} s")
    out.append(f"dropped video frames: {dropped}")
    if ends:
        out.append("ended by: " + ", ".join(f"{name} {n}" for name, n in ends.most_common()))
    out += [f"{n} x {error}" for error, n in errors.most_common(10)]
    if unreadable:
        out.append(f"unreadable lines: {unreadable}")
    if pages:
        out.append(f"{'page':26} {'frames':>8} {'slow':>6} {'worst ms':>9}")
    for name, (count, slow, worst) in sorted(pages.items(), key=lambda p: -p[1][1]):
        out.append(f"{name:26} {count:8} {slow / count:6.1%} {worst:9.0f}")
    return "\n".join(out)


# android.app.ApplicationExitInfo
EXITS = {"1": "itself", "2": "signal", "3": "low memory", "4": "crash", "5": "native crash",
         "6": "not responding", "9": "excessive resource use", "10": "user request",
         "11": "user stopped", "13": "other"}


def main(command="", *arguments):
    if command == "on":
        switch("VERBOSE")
    elif command == "off":
        switch("")
    elif command == "report":
        print(report(Path(arguments[0]).read_text() if arguments else pull()))
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main(*sys.argv[1:])
