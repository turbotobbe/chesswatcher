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
    d=re.search(r" content-desc=\"([^\"]*)\"", n).group(1)
    if re.fullmatch(sys.argv[1], t, re.I) or re.fullmatch(sys.argv[1], d, re.I):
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
adb shell wm size 720x1560
adb shell wm density 280
adb shell am start -W -n chesswatcher.app/.LiveActivity
sleep 8
tap "While using the app|Only this time|Allow"
sleep 10
# corners a1, h1, h8, a8 as fractions of the screen
for c in "15 20" "15 50" "85 50" "85 20"; do
  set -- $c; adb shell input tap $((720 * $1 / 100)) $((1560 * $2 / 100)); sleep 1
done
tap "Start game"
sleep 5
# a longer game, to check the move list, the marks and the buttons
adb shell am force-stop chesswatcher.app
M="g1f3,g8f6,f3g1,f6g8"
adb shell am start -W -n chesswatcher.app/.LiveActivity --es demo "$M,$M,$M,$M,e2e4,e7e5,f1c4,b8c6,d1h5,g8f6,h5f7"
sleep 10
adb exec-out screencap -p > live.png
echo "----- live screen text -----"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
grep -oE ' (text|content-desc)="[^"]+"' ui.xml | tr '\n' ' '; echo
tap "Save or send"
sleep 4
adb exec-out screencap -p > video.png
adb shell input keyevent 4
sleep 2
tap "Undo or correct last move"
sleep 3
adb shell input keyevent 4
sleep 2
tap "Reset"
sleep 2
tap "Reset everything"
sleep 2
tap "Video"
sleep 8
adb logcat -d > logcat.txt
# landscape: does the picture the app reads match what is on screen?
adb shell am force-stop chesswatcher.app
adb shell am start -W -n chesswatcher.app/.LiveActivity --ez dump true
sleep 8
tap "Turn screen"
sleep 15
adb exec-out screencap -p > wide.png
adb pull /sdcard/Android/data/chesswatcher.app/files/picture.png picture.png
for c in "20 25" "20 75" "55 75" "55 25"; do
  set -- $c; adb shell input tap $((1560 * $1 / 100)) $((720 * $2 / 100)); sleep 1
done
sleep 8
adb exec-out screencap -p > snapped.png
tap "Video"
sleep 8
adb exec-out screencap -p > live.png
adb shell input keyevent 4
sleep 5
tap "Start game"
sleep 6
adb exec-out screencap -p > video.png
echo "----- recording -----"
adb shell ls -l /sdcard/Android/data/chesswatcher.app/files/recording
adb shell cat /sdcard/Android/data/chesswatcher.app/files/recording/moves.txt
tap "Save game recording"
sleep 5
adb shell dumpsys activity activities | grep -E 'ResumedActivity'
adb shell input keyevent 4
sleep 3
adb logcat -d > logcat.txt
for f in live video wide picture snapped; do echo "IMG $f BEGIN"; base64 -w 200 $f.png; echo "IMG $f END"; done
echo "----- crash lines -----"
grep -E -A40 'FATAL EXCEPTION|Fatal signal' logcat.txt | head -80
echo "----- foreground -----"
adb shell dumpsys activity activities | grep -E 'ResumedActivity' | tee resumed.txt
grep -q LiveActivity resumed.txt && ! grep -qE 'FATAL EXCEPTION|Fatal signal' logcat.txt
