#!/bin/sh
# Installs the app on an emulator, presses Live, allows the camera and checks that it survives.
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
adb shell am start -W -n chesswatcher.app/.MainActivity
sleep 8
tap "Live"
sleep 5
tap "While using the app|Only this time|Allow"
sleep 30
adb exec-out screencap -p > screen.png
adb logcat -d > logcat.txt
echo "----- screen text -----"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
grep -oE ' text="[^"]+"' ui.xml
echo "----- opencv -----"
grep -iE 'opencv|UnsatisfiedLink' logcat.txt | head -15
echo "----- crash lines -----"
grep -E -A40 'FATAL EXCEPTION|Fatal signal' logcat.txt | head -80
echo "----- foreground -----"
adb shell dumpsys activity activities | grep -E 'ResumedActivity' | tee resumed.txt
grep -q LiveActivity resumed.txt && ! grep -qE 'FATAL EXCEPTION|Fatal signal' logcat.txt
