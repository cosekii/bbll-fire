#!/usr/bin/env python3
"""Act as a phone: find the TV with SSDP, cast a video, control it.

Usage: check_cast.py [bvid] [aid] [cid]
       check_cast.py remote          (the phone page's buttons and queue)
       check_cast.py share TEXT...   (send each text the way the share sheet does)   (both devices on the same LAN; needs openssl)
"""
import base64, html, json, os, re, socket, subprocess, sys, time, urllib.error, urllib.request, zlib

if sys.argv[1:] and not re.match(r"BV\w|remote$|share$", sys.argv[1]):
    sys.exit(__doc__)

KEY = b"1pzhA828t4i.6Oq@".hex()


def payload(data):
    pack = zlib.compressobj(wbits=-15)
    raw = pack.compress(json.dumps(data).encode()) + pack.flush()
    out = subprocess.run(["openssl", "enc", "-aes-128-cbc", "-K", KEY, "-iv", KEY],
                         input=raw, capture_output=True, check=True).stdout
    return base64.urlsafe_b64encode(out).decode()


def discover():
    probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    probe.settimeout(3)
    target = "urn:schemas-upnp-org:device:MediaRenderer:1"
    message = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\n"
               f"MX: 1\r\nST: {target}\r\n\r\n")
    for _ in range(3):
        probe.sendto(message.encode(), ("239.255.255.250", 1900))
    try:
        while True:
            answer = probe.recv(4096).decode(errors="replace")
            if "BBLLFire" in answer:
                return re.search(r"LOCATION: (\S+)", answer, re.I).group(1)
    except socket.timeout:
        sys.exit("FAIL discovery: no BBLLFire answered")


def call(base, action, service="AVTransport", **arguments):
    kind = f"urn:schemas-upnp-org:service:{service}:1"
    body = "".join(f"<{k}>{html.escape(str(v))}</{k}>" for k, v in arguments.items())
    xml = ('<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">'
           f'<s:Body><u:{action} xmlns:u="{kind}"><InstanceID>0</InstanceID>{body}</u:{action}>'
           "</s:Body></s:Envelope>")
    request = urllib.request.Request(f"{base}/{service}/control", xml.encode(),
                                     {"SOAPAction": f'"{kind}#{action}"', "Content-Type": "text/xml"})
    return urllib.request.urlopen(request, timeout=8).read().decode()


def value(text, tag):
    return re.search(f"<{tag}>(.*?)</{tag}>", text, re.S).group(1)


def seconds(text):
    h, m, s = map(int, text.split(":"))
    return h * 3600 + m * 60 + s


def cast(base, data):
    meta = ('<DIDL-Lite xmlns:dc="http://purl.org/dc/elements/1.1/" '
            'xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item><dc:title>cast check</dc:title>'
            f"<upnp:longDescription>{payload(data)}</upnp:longDescription></item></DIDL-Lite>")
    call(base, "SetAVTransportURI", CurrentURI="http://example.invalid/v.mp4", CurrentURIMetaData=meta)
    call(base, "Play", Speed=1)


def state(base):
    return value(call(base, "GetTransportInfo"), "CurrentTransportState")


def position(base):
    return seconds(value(call(base, "GetPositionInfo"), "RelTime"))


def advances(base):
    """PLAYING alone is no proof: a TV whose audio output hangs says so and stands still."""
    start = position(base)
    time.sleep(5)
    now = position(base)
    check("position moves", now - start >= 3, f"{start} s, then {now} s after 5 s")


def wait(base, wanted, limit=20):
    end = time.time() + limit
    while time.time() < end:
        if state(base) == wanted:
            return
        time.sleep(.5)
    sys.exit(f"FAIL: state is {state(base)}, expected {wanted}")


def check(name, ok, detail=""):
    print("ok  " if ok else "FAIL", name, detail)
    if not ok:
        sys.exit(1)


def share(base, text, **headers):
    request = urllib.request.Request(base + "/share", text.encode(), headers)
    try:
        return urllib.request.urlopen(request, timeout=20).status
    except urllib.error.HTTPError as error:
        return error.code


location = os.environ.get("BBLL_LOCATION") or discover()  # an emulator behind adb forward cannot be discovered
base = location.rsplit("/", 1)[0]


def look():
    return json.load(urllib.request.urlopen(base + "/state", timeout=5))


def until(name, test, limit=20):
    end = time.time() + limit
    while not test(now := look()) and time.time() < end:
        time.sleep(.5)
    check(name, test(now), {k: v for k, v in now.items() if k not in ("cover", "qualities")})


if sys.argv[1:2] == ["share"]:
    check("page", "<form" in urllib.request.urlopen(base + "/").read().decode(), base)
    check("other site refused", share(base, "BV1GJ411x7h7", Origin="http://evil.example") == 403)
    check("no video refused", share(base, "https://example.com/ AV1 encoder") == 400)
    for text in sys.argv[2:]:
        check("accepted", share(base, text) == 200, text)
        wait(base, "TRANSITIONING", 5)
        wait(base, "PLAYING", 30)
        info = call(base, "GetPositionInfo")
        print("    plays at", value(info, "RelTime"), "of", value(info, "TrackDuration"))
        advances(base)
    call(base, "Stop"); wait(base, "STOPPED")
    sys.exit()
if sys.argv[1:2] == ["remote"]:
    def post(path, text, **headers):
        request = urllib.request.Request(base + path, text.encode(), headers)
        try:
            return urllib.request.urlopen(request, timeout=10).status
        except urllib.error.HTTPError as error:
            return error.code

    # The TV has to look up the title itself, so this needs a video that is still listed.
    share(base, "BV1Kb411W75N")
    until("plays", lambda s: s["state"] == "PLAYING" and s.get("title") and s["qualities"])
    first = look()
    post("/remote", "pause"); until("pause", lambda s: s["state"] == "PAUSED_PLAYBACK")
    post("/remote", "seek 60000"); until("seek", lambda s: 59000 <= s["position"] <= 61000)
    post("/remote", "skip -10000"); until("skip", lambda s: 48000 <= s["position"] <= 52000)
    post("/remote", "play"); until("play", lambda s: s["state"] == "PLAYING")
    post("/remote", "speed 1.5"); until("speed", lambda s: s["speed"] == 1.5)
    post("/remote", "speed 1"); until("speed back", lambda s: s["speed"] == 1)
    post("/remote", "danmaku"); until("danmaku", lambda s: s["danmaku"] != first["danmaku"])
    post("/remote", "danmaku"); until("danmaku back", lambda s: s["danmaku"] == first["danmaku"])
    lowest = len(first["qualities"]) - 1
    post("/remote", f"quality {lowest}")
    until("quality", lambda s: s["quality"] == first["qualities"][lowest] and s["state"] == "PLAYING")
    # The TV tells Bilibili the position every 15 s.
    post("/remote", "seek 120000"); time.sleep(20)
    share(base, "BV1Kb411W75N")
    until("resumes", lambda s: s["state"] == "PLAYING" and s["position"] > 115000)
    share(base, "https://www.bilibili.com/video/BV1Kb411W75N?t=30")
    until("time in link wins", lambda s: s["state"] == "PLAYING" and 27000 < s["position"] < 60000)
    share(base, "https://www.bilibili.com/video/BV1mMtTeZEPQ?p=2&t=200"); time.sleep(25)
    share(base, "https://www.bilibili.com/video/BV1mMtTeZEPQ?t=100"); time.sleep(8)
    until("time in link keeps part 1", lambda s: s["state"] == "PLAYING" and s["duration"] > 3400000 and 97000 < s["position"] < 130000)
    share(base, "https://www.bilibili.com/bangumi/play/ep15661?t=300"); time.sleep(28)
    episode = look()["duration"]
    share(base, "https://www.bilibili.com/bangumi/play/ss877")
    until("series resumes", lambda s: s["state"] == "PLAYING" and s["duration"] == episode and s["position"] > 295000)
    for bad in ("speed 99", "speed NaN", "seek x", "nonsense", "key POWER", "volume x", ""):
        check("refused", post("/remote", bad) == 400, repr(bad))
    check("other site refused", post("/remote", "stop", Origin="http://evil.example") == 403)
    post("/queue", "【第一个】 BV1HEf2YWEvs"); post("/queue", "BV1GJ411x7h7")
    until("queue", lambda s: s["queue"] == ["第一个", "BV1GJ411x7h7"])
    post("/remote", "drop 1"); until("drop", lambda s: s["queue"] == ["第一个"])
    post("/remote", "next")
    until("queue plays", lambda s: not s["queue"] and s.get("bvid") == "BV1HEf2YWEvs" and s["state"] == "PLAYING", 30)
    post("/remote", "key DPAD_CENTER"); check("key", post("/remote", "key BACK") == 200)
    post("/remote", "stop"); until("stop", lambda s: s["state"] == "STOPPED")
    sys.exit()
description = urllib.request.urlopen(location, timeout=5).read().decode()
check("discovery", "MediaRenderer:1" in description, value(description, "friendlyName"))
for service in ("AVTransport", "RenderingControl", "ConnectionManager"):
    check(service + ".xml", "<action>" in urllib.request.urlopen(f"{base}/{service}.xml").read().decode())
video = {"bvid": sys.argv[1] if len(sys.argv) > 1 else "BV1GJ411x7h7", "startPos": 30}
if len(sys.argv) > 3:
    video.update(aid=int(sys.argv[2]), cid=int(sys.argv[3]))
started = time.time()
cast(base, video)
wait(base, "PLAYING")
check("cast plays", 25 <= position(base) <= 45, f"at {position(base)} s, {time.time() - started:.1f} s")
length = seconds(value(call(base, "GetPositionInfo"), "TrackDuration"))
check("duration", length > 0, f"{length} s")
advances(base)
call(base, "Pause"); wait(base, "PAUSED_PLAYBACK"); check("pause", True)
call(base, "Seek", Unit="REL_TIME", Target="00:01:30"); time.sleep(1)
check("seek", 88 <= position(base) <= 95, f"at {position(base)} s")
call(base, "Play", Speed=1); wait(base, "PLAYING"); check("resume", True)
check("volume read", 0 <= int(value(call(base, "GetVolume", "RenderingControl", Channel="Master"), "CurrentVolume")) <= 100)
try:
    call(base, "SetAVTransportURI", CurrentURI="http://example.invalid/a.mp4", CurrentURIMetaData="")
    check("foreign link refused", False)
except urllib.error.HTTPError as error:
    check("foreign link refused", error.code == 500)
# The video before it may still play. Past the opening, which the TV skips: that jump would look like progress.
share(base, "https://www.bilibili.com/bangumi/play/ep15660?t=300")
until("episode opens", lambda s: s.get("bvid") == "BV1ix411c7z7" and s["state"] == "PLAYING" and s["position"] >= 300000)
advances(base)
call(base, "Stop"); wait(base, "STOPPED"); check("stop", True)
try:
    cast(base, {"bvid": "BV1"})
    check("malformed number refused", False)
except urllib.error.HTTPError as error:
    check("malformed number refused", error.code == 500 and state(base) == "STOPPED")
