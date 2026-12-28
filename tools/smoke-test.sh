#!/bin/sh
# Starts the app on an emulator, taps four corners, takes a photo and checks that the model answers.
set -e
adb install -g board-squares.apk
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -W -n chesswatcher.squares/chesswatcher.app.MainActivity
sleep 15
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null && adb shell cat /sdcard/ui.xml; }
# Screen size as turned, read from a screenshot.
adb exec-out screencap -p > screen.png
size=$(python3 -c "from PIL import Image; print(*Image.open('screen.png').size)")
w=${size% *}; h=${size#* }
echo "screen $w x $h"
for p in "30 30" "65 30" "68 75" "27 75"; do
  adb shell input tap $((w * ${p% *} / 100)) $((h * ${p#* } / 100)); sleep 1
done
sleep 8
dump | grep -o 'text="Tap[^"]*"\|text="Press[^"]*"\|text="Snap[^"]*"\|text="No clear[^"]*"' || true
button=$(dump | tr '>' '\n' | grep 'content-desc="Take photo"' | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/')
set -- $button
echo "button $button"
adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
sleep 30
adb exec-out screencap -p > screen.png
dump | grep -o 'text="[^"]*"'
adb logcat -d | grep -E "AndroidRuntime|chesswatcher|ANR in" | tail -30 || true
# Small copy of the screen for the log.
python3 -c "from PIL import Image; Image.open('screen.png').convert('RGB').resize((640, $h * 640 // $w)).save('small.jpg', quality=50)" \
  && echo SHOT "$(base64 -w0 small.jpg)" || true
dump | grep -q 'squares occupied'
# Correct a square, save the image and export it.
# Report: the bug and save buttons share a place at the top right. Then send.
# at the top right. uiautomator reports no bounds for buttons
# that close to the edge, so it is tapped by position.
corner() { adb shell input tap $((w * 93 / 100)) $((h * $1 / 1000)); }
corner 115; sleep 3
adb shell input tap $((w * 65 / 100)) $((h * 55 / 100)); sleep 2
adb exec-out screencap -p > screen.png
python3 -c "from PIL import Image; Image.open('screen.png').convert('RGB').resize((640, $h * 640 // $w)).save('board.jpg', quality=50)" \
  && echo BOARD "$(base64 -w0 board.jpg)" || true
corner 115; sleep 3
dump | grep -o 'text="[^"]\+"'
dump | grep -q 'Saved with 1 corrected'
corner 280; sleep 6
adb shell ls /sdcard/Download | grep chess-samples
