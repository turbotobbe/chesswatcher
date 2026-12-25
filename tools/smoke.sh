#!/bin/sh
# Installs the app on an emulator, allows the camera, sets corners, starts a game, opens Video and checks that it survives.
tap() {
  for i in 1 2 3 4 5 6; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
    xy=$(python3 -c '
import re,sys
for n in re.findall(r"<node [^>]*>", open("ui.xml").read()):
    t=re.search(r" text=\"([^\"]*)\"", n).group(1)
    if re.fullmatch(sys.argv[1], t, re.I):
        a=list(map(int,re.findall(r"\d+", re.search(r"bounds=\"([^\"]*)\"", n).group(1))))
        print((a[0]+a[2])//2, (a[1]+a[3])//2); break
' "$1")
    if [ -n "$xy" ]; then adb shell input tap $xy; return 0; fi
    sleep 5
  done
  echo "button not found: $1"; return 1
}
adb install app/build/outputs/apk/debug/app-debug.apk || exit 1
adb logcat -c
adb shell am start -W -n chesswatcher.app/.LiveActivity
sleep 8
tap "While using the app|Only this time|Allow"
sleep 10
# corners a1, h1, h8, a8 as fractions of the screen
set -- $(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | tr x ' ')
W=$1; H=$2
for c in "15 25" "15 60" "85 60" "85 25"; do
  set -- $c; adb shell input tap $((W * $1 / 100)) $((H * $2 / 100)); sleep 1
done
tap "Start game"
sleep 10
adb exec-out screencap -p > screen.png
echo "----- live screen text -----"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
grep -oE ' text="[^"]+"' ui.xml
tap "Video"
sleep 8
adb exec-out screencap -p > video.png
convert screen.png -resize 360x -quality 55 live.jpg
convert video.png -resize 360x -quality 55 video.jpg
for f in live video; do echo "IMG $f BEGIN"; base64 -w 200 $f.jpg; echo "IMG $f END"; done
adb logcat -d > logcat.txt
echo "----- crash lines -----"
grep -E -A40 'FATAL EXCEPTION|Fatal signal' logcat.txt | head -80
echo "----- foreground -----"
adb shell dumpsys activity activities | grep -E 'ResumedActivity' | tee resumed.txt
grep -q VideoActivity resumed.txt && ! grep -qE 'FATAL EXCEPTION|Fatal signal' logcat.txt
