#!/usr/bin/env bash
# Counts the updates that reach the screen while a recording streams into the widget.
# It screen-records the launcher, crops to the widget body (below the progress bar, which
# animates on its own), and counts the frames whose pixels differ from the frame before.
#
#   tools/count-updates.sh <gap ms between chunks> [replay]
set -euo pipefail
gap=$1
replay=${2:-brief}
pkg=dev.shinyaigeek.openui.glance.sample
out=$(mktemp -d)
adb shell screenrecord --time-limit 30 --bit-rate 20000000 /sdcard/stream.mp4 &
recorder=$!
sleep 1.5
adb logcat -c
adb shell am broadcast -n $pkg/.BenchReceiver --es test stream --es replay "$replay" --el gap "$gap" >/dev/null
until adb logcat -d -s OpenUIBench:I | grep -q 'stream '; do sleep 0.5; done
sleep 1.5
adb shell pkill -INT screenrecord || true
wait $recorder || true
sleep 1
adb pull /sdcard/stream.mp4 "$out/stream.mp4" >/dev/null
ffmpeg -v error -i "$out/stream.mp4" -vf "crop=960:1480:60:262,scale=240:370,format=gray" -f framemd5 "$out/frames.txt"
changed=$(grep -v '^#' "$out/frames.txt" | awk -F, '{ if ($NF != last) n++; last = $NF } END { print n - 1 }')
line=$(adb logcat -d -s OpenUIBench:I | grep 'stream ' | sed 's/.*OpenUIBench: //')
total=$(sed 's/.*totalMs=\([0-9]*\).*/\1/' <<<"$line")
echo "$line"
awk -v n="$changed" -v ms="$total" 'BEGIN { printf "screen: %d changed frames in %.1f s = %.1f updates/s\n", n, ms / 1000, n * 1000 / ms }'
rm -rf "$out"
