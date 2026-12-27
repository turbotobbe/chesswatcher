#!/bin/sh
# Starts the app on an emulator, taps four corners, takes a photo and checks that the model answers.
set -e
adb install -g board-squares.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -W -n chesswatcher.squares/chesswatcher.app.MainActivity
sleep 15
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null && adb shell cat /sdcard/ui.xml; }
# Screen size as turned, from the outermost view.
size=$(dump | grep -o 'bounds="\[0,0\]\[[0-9]*,[0-9]*\]"' | head -1 | sed 's/.*\]\[\([0-9]*\),\([0-9]*\)\].*/\1 \2/')
w=${size% *}; h=${size#* }
for p in "30 30" "65 30" "68 75" "27 75"; do
  adb shell input tap $((w * ${p% *} / 100)) $((h * ${p#* } / 100)); sleep 1
done
sleep 8
button=$(dump | tr '>' '\n' | grep 'content-desc="Take photo"' | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/')
set -- $button
adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
sleep 30
adb exec-out screencap -p > screen.png
dump | grep -o 'text="[^"]*"'
dump | grep -q 'squares occupied'
