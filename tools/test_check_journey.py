#!/usr/bin/env python3
"""Runs check_journey.py against made-up emulators: it passes the good one and fails the others."""
import contextlib
import io
import itertools
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import check_journey

CARDS = ["first", "second & more", "third"]
CODES = {str(code): key for key, code in check_journey.KEYS.items()}


class Emulator:
    """An app with a top bar over one row of cards. [fault] is what is wrong with it."""

    def __init__(self, fault=None):
        self.fault = fault
        self.agreed, self.accept, self.row, self.column = False, False, 0, 0
        self.playing, self.paused, self.codecs = False, False, 1
        self.online, self.waiting = True, False

    def screen(self):
        def node(name, text="", focused=False, inside=""):
            text = text.replace("&", "&amp;")
            return (f'<node resource-id="x:id/{name}" text="{text}" selected="true" '
                    f'focused="{str(focused).lower()}" bounds="{text}">{inside}</node>')

        if not self.agreed:
            return node("button1", focused=self.accept)
        if self.waiting and self.fault != "hides the outage":
            return node("message", "网络断开，正在重连…")
        cards = [] if self.fault == "no videos" else CARDS
        return node("button_home", focused=self.row == 0) + "".join(
            node("click_view", title, self.row == 1 and self.column == place,
                 node("text_duration", "1:00") + node("textView", title))
            for place, title in enumerate(cards))

    def press(self, key):
        if not self.agreed:
            self.agreed = self.accept and key == "center"
            self.accept = self.accept or key == "right"
        elif self.playing:
            self.paused = key == "pause" or self.paused and key != "play"
            if key == "play" and self.fault == "changes the codec":
                self.codecs = 2
            if key == "back":
                self.playing = False
                self.column = 0 if self.fault == "forgets the card" else self.column
        elif key == "down":
            self.row = 1
        elif key == "right":
            self.column += 1
        elif key == "center":
            self.playing, self.paused, self.waiting = True, False, not self.online

    def adb(self, *arguments):
        command = arguments[-1]
        if command == "devices":
            name = "10.0.0.9:5555" if self.fault == "is a TV" else "emulator-1"
            return f"List of devices attached\n{name}\tdevice\n".encode()
        if command.startswith("input"):
            self.press(CODES[command.split()[-1]])
        if "svc" in command and self.fault != "stays online":
            self.online = "enable" in command
            self.waiting = self.waiting and self.fault == "never reconnects"
        answer = ""
        if "uiautomator" in command:
            answer = f"<hierarchy>{self.screen()}</hierarchy>"
        elif command.startswith("pm path") and self.fault != "has no app":
            answer = "package:/base.apk"
        elif command.startswith("dumpsys package"):
            answer = "versionName=1.0"
        elif command.startswith("dumpsys connectivity"):
            answer = f"Active default network: {100 if self.online else 'none'}"
        elif command.startswith("dumpsys media_session") and self.playing:
            stuck = self.fault in ("stands still", "changes the codec") and self.codecs == 1
            position = 6000 if self.paused and not stuck else 0
            answer = (f"BBLLFire {check_journey.PACKAGE}/x state={2 if self.paused else 3}, "
                      f"position={position}, description={CARDS[self.column]}, owner")
        elif command == "logcat -d -s System.out" and self.playing and not self.waiting:
            answer = "BBLLDiag video format codecs=avc1 852x480\n" * self.codecs + \
                "BBLLDiag first frame position=0\nBBLLDiag state=buffering position=0"
        elif command == "logcat -d -b crash" and self.fault == "crashes":
            answer = check_journey.PACKAGE
        return answer.encode()


def walk(fault=None, *expected):
    """The exit code and what was printed."""
    clock = itertools.count()
    output = io.StringIO()
    with tempfile.TemporaryDirectory() as folder, \
            mock.patch.object(check_journey, "adb", Emulator(fault).adb), \
            mock.patch.object(check_journey, "EVIDENCE", Path(folder)), \
            mock.patch("time.sleep"), mock.patch("time.monotonic", lambda: next(clock)), \
            mock.patch.dict(os.environ), contextlib.redirect_stdout(output):
        os.environ.pop("ANDROID_SERIAL", None)
        try:
            check_journey.journey(*expected)
            code = 0
        except check_journey.Stop as stop:
            code = stop.code
    return code, output.getvalue()


class CheckJourneyTest(unittest.TestCase):
    def expect(self, code, step, *arguments):
        found, output = walk(*arguments)
        self.assertEqual(code, found, output)
        self.assertIn(step, output)

    def test_a_good_app_passes(self):
        self.expect(0, "ok   no crash")
        self.expect(0, "ok   lose the network")
        self.expect(0, "ok   no crash", None, CARDS[1])
        self.expect(0, "after another codec", "changes the codec")

    def test_names_the_step_that_failed(self):
        self.expect(1, "FAIL go to a card", None, "another card")
        self.expect(1, "avc1", "stands still")
        self.expect(1, "FAIL come back", "forgets the card")
        self.expect(1, "FAIL no crash", "crashes")
        self.expect(1, "FAIL lose the network", "hides the outage")
        self.expect(1, "FAIL lose the network", "never reconnects")

    def test_what_is_missing_is_not_a_failure(self):
        self.expect(2, "", "is a TV")
        self.expect(2, "", "has no app")
        self.expect(3, "NONE go to a card", "no videos")
        self.expect(0, "skip lose the network", "stays online")

    def test_leaves_the_network_on(self):
        for fault in None, "hides the outage", "never reconnects":
            emulator = Emulator(fault)
            with mock.patch.object(sys.modules[__name__], "Emulator", lambda _: emulator):
                walk(fault)
            self.assertTrue(emulator.online, fault)


if __name__ == "__main__":
    unittest.main()
