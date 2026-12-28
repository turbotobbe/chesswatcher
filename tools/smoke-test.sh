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
dp=$(adb shell wm density | tail -1 | sed 's/.*: //' | tr -d '\r')
px() { echo $(($1 * dp / 160)); }
text() { dump | grep -o 'text="[^"]\+"' || true; }
expect() { text; dump | grep -q "$1"; }
shot() {
  adb exec-out screencap -p > screen.png
  python3 -c "from PIL import Image; Image.open('screen.png').convert('RGB').resize((640, $h * 640 // $w)).save('small.jpg', quality=50)" \
    && echo "$1" "$(base64 -w0 small.jpg)" || true
}
camera() { adb shell input tap $((w - $(px 60))) $((h / 2)); }
right() { adb shell input tap $((w - $(px 60))) $1; }

# The starting position. (The emulator's scene has a moving screen, so a second picture
# here would not be a test of "nothing moved"; the logic tests cover that.)
camera; sleep 30
expect 'Game started'
side=$(dump | grep -o 'White on the [a-z]*' | sed 's/.* //')

# Make 1. e4 by correcting the board: e2 from white over black to empty, e4 to white.
right $(px 46); sleep 3
square() { # where a chess square is drawn on the board to correct
  python3 - "$1" "$side" $w $h $dp <<'PY'
import sys
name, side = sys.argv[1], sys.argv[2]
w, h, dpi = map(int, sys.argv[3:])
dp = dpi / 160
f, r = 'abcdefgh'.index(name[0]), int(name[1]) - 1
row, col = {'near': (7 - r, f), 'left': (f, r), 'far': (r, 7 - f), 'right': (7 - f, 7 - r)}[side]
right = w - 118 * dp
length = min(h - 72 * dp, right * 0.6)
print(int(right - length + (col + .5) * length / 8), int(60 * dp + (row + .5) * length / 8))
PY
}
adb shell input tap $(square e2); sleep 1
adb shell input tap $(square e2); sleep 1
adb shell input tap $(square e4); sleep 1
shot BOARD
right $(px 46); sleep 4
expect '1\. e4'
shot SHOT

# The game survives the app being closed.
adb shell am force-stop chesswatcher.squares
adb shell am start -W -n chesswatcher.squares/chesswatcher.app.MainActivity
sleep 12
expect 'Game restored'

# Done: the notation, and the photos as a zip.
right $((h - $(px 110))); sleep 3
expect '1\. e4'
shot SHEET
set -- $(dump | tr '>' '\n' | grep 'text="Send photos"' | sed 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/')
adb shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2)); sleep 8
adb shell ls /sdcard/Download | grep chess-game
adb logcat -d | grep -E "FATAL|AndroidRuntime: " | grep -i chesswatcher || true

# A picture after a move still works on a restored game.
adb shell input keyevent 4; sleep 3
adb shell am start -W -n chesswatcher.squares/chesswatcher.app.MainActivity; sleep 8
camera; sleep 30
text
adb logcat -d | grep -E "FATAL" -A8 | tail -20
! adb logcat -d | grep -q "FATAL EXCEPTION"
