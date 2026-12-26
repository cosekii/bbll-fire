#!/usr/bin/env python3
"""Walks through the installed app on an emulator with the keys of a remote.

check_journey.py [TITLE]

Opens the app, goes to a video on the recommended page, plays it, and comes back to the same card.
Then opens it again without a network, and expects it to play once the network is back. An emulator
that stays online skips this step.
TITLE is the card to expect; a wrong one shows that the check can fail. Several emulators: set
ANDROID_SERIAL. Other devices are refused.

Exit code: 0 passed, 1 a step failed, 2 nothing to test on, 3 the page has no videos.
"""
import hashlib
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ElementTree
from pathlib import Path

PACKAGE = "io.github.cosekii.bbllfire"
EVIDENCE = Path(__file__).resolve().parent.parent / "app/build/journey"
SCREEN = "/data/local/tmp/journey.xml"
KEYS = {"up": 19, "down": 20, "left": 21, "right": 22, "center": 23, "back": 4, "play": 126,
        "pause": 127}
WAIT = 30
PLAY_SECONDS = 6
FAILED, NO_DEVICE, NO_CONTENT = 1, 2, 3


class Stop(Exception):
    def __init__(self, code, reason):
        super().__init__(reason)
        self.code = code


def adb(*arguments):
    """The bytes that adb prints."""
    try:
        return subprocess.run(["adb", *arguments], stdin=subprocess.DEVNULL, capture_output=True,
                              timeout=60).stdout
    except FileNotFoundError:
        raise Stop(NO_DEVICE, "adb is not in PATH") from None


def shell(command):
    return adb("shell", command).decode(errors="replace")


def choose_emulator():
    lines = adb("devices").decode().splitlines()[1:]
    ready = [line.split()[0] for line in lines if line.endswith("\tdevice")]
    emulators = [serial for serial in ready if serial.startswith("emulator-")]
    wanted = os.environ.get("ANDROID_SERIAL")
    if wanted:
        emulators = [serial for serial in emulators if serial == wanted]
    if len(emulators) != 1:
        raise Stop(NO_DEVICE, f"need exactly one emulator, or its name in ANDROID_SERIAL; "
                              f"asked for {wanted}, found {emulators}")
    os.environ["ANDROID_SERIAL"] = emulators[0]
    return emulators[0]


def describe_app():
    path = shell(f"pm path {PACKAGE}").strip().removeprefix("package:")
    if not path:
        raise Stop(NO_DEVICE, f"{PACKAGE} is not installed")
    version = re.search(r"versionName=(\S+)", shell(f"dumpsys package {PACKAGE}"))[1]
    digest = hashlib.sha256(adb("exec-out", f"cat {path}")).hexdigest()
    return f"{version} sha256={digest[:16]}"


def nodes():
    """What is on the screen. Empty while it moves, when Android cannot read it."""
    text = shell(f"rm -f {SCREEN}; uiautomator dump {SCREEN} >/dev/null 2>&1; cat {SCREEN}")
    try:
        return list(ElementTree.fromstring(text).iter("node"))
    except ElementTree.ParseError:
        return []


def name(node):
    return node.get("resource-id", "").rpartition("/")[2]


def find(wanted, screen):
    return next((node for node in screen if name(node) == wanted), None)


def focused(screen):
    return next((node for node in screen if node.get("focused") == "true"), None)


def focused_name(screen):
    node = focused(screen)
    return "" if node is None else name(node)


def card(screen):
    """Title and place of the focused video, or None. Live rooms have no duration."""
    node = focused(screen)
    if node is None or find("text_duration", node.iter("node")) is None:
        return None
    return " ".join(find("textView", node.iter("node")).get("text").split()), node.get("bounds")


def press(key):
    shell(f"input keyevent {KEYS[key]}")
    time.sleep(.7)


def wait_for(what, look, seconds=WAIT, code=FAILED):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        found = look()
        if found:
            return found
        time.sleep(.5)
    raise Stop(code, f"{what}: not within {seconds} s")


def move(key, what, look, times=10):
    """Presses [key] until [look] finds something on the screen."""
    for _ in range(times):
        found = look(nodes())
        if found:
            return found
        press(key)
    raise Stop(FAILED, f"{what}: not after {times} times {key}")


def session():
    """State, position and title that the app reports to Android; the position is of the last change."""
    part = shell("dumpsys media_session").partition(f"BBLLFire {PACKAGE}/")[2]
    state = re.search(r"state=(?:\w+\()?(\d+)\)?, position=(\d+)", part)
    title = re.search(r"description=(.*)", part)
    if not state or not title:
        return None
    return int(state[1]), int(state[2]), " ".join(title[1].split())


def open_app():
    shell("logcat -c; logcat -b crash -c")
    shell(f"am force-stop {PACKAGE}; am start -n {PACKAGE}/com.xx.blbl.ui.MainActivity")

    def ready():
        screen = nodes()
        if find("button1", screen) is not None:  # The agreement of a new installation.
            press("right")
            press("center")
            return None
        return find("button_home", screen) is not None

    wait_for("the top bar", ready)


def go_to_card():
    home = find("button_home", nodes())
    if home is None or home.get("selected") != "true":
        move("up", "the top bar", lambda screen: focused_name(screen).startswith("button_"))
        move("left", "the recommended page",
             lambda screen: focused_name(screen) == "button_home")
        press("center")
    wait_for("videos on the page", lambda: find("text_duration", nodes()) is not None,
             code=NO_CONTENT)
    move("down", "a card", card)
    press("right")  # Away from the card that gets the focus by default.
    return move("right", "a video", card, times=3)


def playback_log():
    """It has no signed addresses or cookie values."""
    lines = shell("logcat -d -s System.out").splitlines()
    return [line.partition("BBLLDiag ")[2] for line in lines if "BBLLDiag " in line]


def codecs():
    """What the player gave to a decoder, oldest first."""
    return [line.split()[2] for line in playback_log() if line.startswith("video format")]


def advance():
    """How many ms the video goes on in PLAY_SECONDS. Leaves it paused."""
    start = wait_for("a media session", session)[1]
    time.sleep(PLAY_SECONDS)
    press("pause")
    return wait_for("the pause", lambda: (session() or [0])[0] == 2 and session(), 5)[1] - start


def watch(title):
    wait_for("the first frame", lambda: any("first frame" in line for line in playback_log()))
    playing = wait_for("a media session", session)[2]
    if not playing.startswith(title):
        raise Stop(FAILED, f"the player shows {playing!r}")
    enough = PLAY_SECONDS * 1000 / 2
    gone, note = advance(), ""
    if gone < enough:
        # Some decoders return no pictures for some videos. The app then takes another codec.
        first = len(codecs())
        press("play")
        wait_for(f"only {gone} ms in {PLAY_SECONDS} s with {codecs()}, and another codec",
                 lambda: len(codecs()) > first)
        gone, note = advance(), " after another codec"
    if gone < enough:
        raise Stop(FAILED, f"only {gone} ms in {PLAY_SECONDS} s with {codecs()}")
    return f"{gone} ms in {PLAY_SECONDS} s{note}, {codecs()}"


def network(change):
    """Older images let only root do this, and svc crashes for others."""
    shell(f"for n in wifi data; do su 0 svc $n {change} || svc $n {change}; done >/dev/null 2>&1")


def lose_network(title):
    """Opens the focused video offline. None if the emulator stays online."""
    network("disable")
    try:
        wait_for("offline", lambda: "Active default network: none" in shell("dumpsys connectivity"),
                 10)
    except Stop:
        return None
    shell("logcat -c -b main")  # Forgets the first playback, but keeps crashes.
    press("center")
    wait_for("a message about the network",
             lambda: any("正在重连" in node.get("text", "") for node in nodes()))
    network("enable")
    return watch(title)


def come_back(before):
    press("back")
    if session():  # The first press may close the controls.
        press("back")
    after = wait_for("a card with the focus", lambda: card(nodes()), 10)
    if after != before:
        raise Stop(FAILED, f"the focus is on {after}, not on {before}")


def keep_evidence(serial):
    folder = EVIDENCE / serial
    folder.mkdir(parents=True, exist_ok=True)
    (folder / "screen.png").write_bytes(adb("exec-out", "screencap -p"))
    (folder / "playback.log").write_text("\n".join(playback_log()))
    return folder


def journey(expected=None):
    serial = choose_emulator()
    print(f"{serial}, Android {shell('getprop ro.build.version.release').strip()}, "
          f"app {describe_app()}")
    step = "open the app"
    try:
        open_app()
        print("ok  ", step)
        step = "go to a card"
        chosen = go_to_card()
        if expected and chosen[0] != expected:
            raise Stop(FAILED, f"the focus is on {chosen[0]!r}, not on {expected!r}")
        print("ok  ", step, chosen[0])
        step = "play"
        press("center")
        print("ok  ", step, watch(chosen[0]))
        step = "come back"
        come_back(chosen)
        print("ok  ", step)
        step = "lose the network"
        played = lose_network(chosen[0])
        if played:
            come_back(chosen)
        print("ok  " if played else "skip", step, played or "- this emulator stays online")
        step = "no crash"
        if PACKAGE in shell("logcat -d -b crash"):
            raise Stop(FAILED, "see adb logcat -b crash")
        print("ok  ", step)
    except Stop as stop:
        print("NONE" if stop.code == NO_CONTENT else "FAIL", step, "-", stop)
        print("kept in", keep_evidence(serial))
        raise
    finally:
        network("enable")
        shell(f"rm -f {SCREEN}")


if __name__ == "__main__":
    try:
        journey(*sys.argv[1:])
    except Stop as problem:
        if problem.code == NO_DEVICE:
            print("STOP", problem)
        sys.exit(problem.code)
