#!/usr/bin/env python3
"""Runs check_cast.py against made-up TVs: it passes the good one and fails the ones that lie."""
import json
import os
import re
import subprocess
import sys
import threading
import time
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

SCRIPT = Path(__file__).with_name("check_cast.py")
EPISODE = "BV1ix411c7z7"
LIES = {
    None: [],
    "keeps the old video": ["FAIL episode opens"],
    "stands still": ["FAIL position moves"],
}


class Tv(BaseHTTPRequestHandler):
    """Plays what it is sent, unless [lie] says how it treats an episode. One class for each TV."""
    lie = None
    state, bvid, start, since, links = "STOPPED", "", 30.0, 0.0, 0

    def log_message(self, *_):
        pass

    def position(self):
        stands = self.state != "PLAYING" or self.lie == "stands still" and self.bvid == EPISODE
        return self.start + (0 if stands else time.time() - self.since)

    def play(self, bvid, start):
        tv = type(self)
        tv.state, tv.bvid, tv.start, tv.since = "PLAYING", bvid, start, time.time()

    def answer(self, text="", status=200):
        self.send_response(status)
        self.end_headers()
        self.wfile.write(text.encode())

    def do_GET(self):
        if self.path == "/state":
            return self.answer(json.dumps(
                {"state": self.state, "bvid": self.bvid, "position": self.position() * 1000}))
        self.answer("MediaRenderer:1 <friendlyName>TV</friendlyName> <action>")

    def do_POST(self):
        tv = type(self)
        self.rfile.read(int(self.headers["Content-Length"]))
        action = self.headers.get("SOAPAction", "").strip('"').split("#")[-1]
        if self.path == "/share" and self.lie != "keeps the old video":
            self.play(EPISODE, 300.0)
        elif action == "SetAVTransportURI":
            tv.links += 1
            if tv.links > 1:  # Only the first link names a video.
                return self.answer(status=500)
        elif action == "Play":
            self.play("BV1GJ411x7h7", self.start)
        elif action == "Pause":
            tv.start, tv.state = self.position(), "PAUSED_PLAYBACK"
        elif action == "Seek":
            tv.start = 90.0
        elif action == "Stop":
            tv.state = "STOPPED"
        clock = time.strftime("%H:%M:%S", time.gmtime(self.position()))
        self.answer(f"<CurrentTransportState>{self.state}</CurrentTransportState>"
                    f"<RelTime>{clock}</RelTime><TrackDuration>00:10:00</TrackDuration>"
                    "<CurrentVolume>5</CurrentVolume>")


def check(lie):
    server = ThreadingHTTPServer(("127.0.0.1", 0), type("Tv", (Tv,), {"lie": lie}))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    location = f"http://127.0.0.1:{server.server_port}/description.xml"
    return subprocess.Popen([sys.executable, SCRIPT], env={**os.environ, "BBLL_LOCATION": location},
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)


class CheckCastTest(unittest.TestCase):
    def test_an_episode_has_to_play(self):
        running = [(lie, check(lie)) for lie in LIES]  # All at the same time.
        for lie, process in running:
            output = process.communicate(timeout=60)[0]
            with self.subTest(lie=lie):
                self.assertEqual(LIES[lie], re.findall("^FAIL [a-z ]*[a-z]", output, re.M), output)
                self.assertEqual(bool(LIES[lie]), process.returncode != 0, output)


if __name__ == "__main__":
    unittest.main()
