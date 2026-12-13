#!/usr/bin/env bash
# Shows the launcher page the pinned widget is on (the second page on a stock Pixel launcher,
# where the first page has no room for a 4 x 5 widget).
set -euo pipefail
adb shell input keyevent KEYCODE_HOME
sleep 0.7
adb shell input keyevent KEYCODE_HOME
sleep 0.7
adb shell input swipe 900 1300 150 1300 120
sleep 1
