#!/usr/bin/env python3
"""Drives the launcher over adb for the on-device checks: find a view by its text, tap it, take a screenshot.

    tools/ui.py tap "Month"          tap the first view whose text or description contains "Month"
    tools/ui.py find "Month"         print its bounds
    tools/ui.py shot docs/x.png      save a screenshot
    tools/ui.py texts                print every visible text

ANDROID_SERIAL picks the device.
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], check=True, capture_output=True).stdout
    return out if binary else out.decode()


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return list(ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml")).iter("node"))


def label(node):
    return node.get("text") or node.get("content-desc")[:200] or ""


def find(text):
    exact = [n for n in nodes() if label(n) == text]
    partial = exact or [n for n in nodes() if text in label(n)]
    if not partial:
        sys.exit(f"no view with text {text!r}")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", partial[0].get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2, partial[0]


command, *rest = sys.argv[1:]
if command == "tap":
    x, y, _ = find(rest[0])
    adb("shell", "input", "tap", str(x), str(y))
    print(f"tapped {rest[0]!r} at {x},{y}")
elif command == "find":
    x, y, node = find(rest[0])
    print(x, y, node.get("class"), node.get("checked"))
elif command == "shot":
    open(rest[0], "wb").write(adb("exec-out", "screencap", "-p", binary=True))
elif command == "texts":
    print("\n".join(t for t in map(label, nodes()) if t))
