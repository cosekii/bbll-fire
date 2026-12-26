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
    """
    app, waiting, playing = "", None, False
    starts, memory, first, stalls = [], [], [], []
    dropped, ends, errors = 0, Counter(), Counter()
    pages = defaultdict(lambda: [0, 0, 0.0])
    for line in text.splitlines():
        stamp, _, event = line.partition(" ")
        if not stamp.isdigit():
            continue
        now = int(stamp)
        field = dict(re.findall(r"(\w+)=(\S*)", event))
        if event.startswith("app "):
            app = "version {version}, {}, SDK {sdk}".format(
                re.search("model=(.*) sdk=", event)[1], **field)
            waiting, playing = None, False
        elif event.startswith("start "):
            starts.append(int(field["ms"]))
        elif event.startswith("memory "):
            memory.append(int(field["pss"]) // 1024)
        elif event.startswith("frames "):
            page = pages[field["page"] or "?"]
            page[0] += int(field["n"])
            page[1] += int(field["slow"])
            page[2] = max(page[2], float(field["max"]))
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
    out = [app or "no start of the app in the record"]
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
