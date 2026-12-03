#!/bin/bash
# Walks the app through ci/scenes.txt on a running emulator and saves PNG
# screenshots plus UI dumps to shots/. Called by .github/workflows/emulator.yml.
set -u
PKG=com.plbox.app
ACT=$PKG/.MainActivity
OUT=shots
mkdir -p "$OUT"

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS || true

# Clean status bar: fixed clock, full battery and signal, no notification icons.
adb shell settings put global sysui_demo_allowed 1
demo() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" > /dev/null; }
demo enter
demo clock -e hhmm 1930
demo battery -e level 100 -e plugged false
demo network -e wifi show -e level 4 -e mobile show -e datatype none -e level 4
demo notifications -e visible false

W=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | cut -dx -f1)
H=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | cut -dx -f2)

link() { adb shell am start -n $ACT -a android.intent.action.VIEW -d "$1" > /dev/null; }
shot() {
  adb exec-out screencap -p > "$OUT/$1.png"
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb pull /sdcard/ui.xml "$OUT/$1.xml" > /dev/null 2>&1
}
scroll() { adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 450; sleep 2; }

run_scenes() {
  local suffix=$1
  # Read scenes on fd 3: adb would otherwise swallow the rest of the list from stdin.
  while IFS='|' read -r name url pages <&3; do
    name=$(echo $name); url=$(echo $url); pages=$(echo ${pages:-0})
    link "$url"
    sleep 6
    shot "$name$suffix"
    for i in $(seq 1 "$pages"); do scroll; shot "$name$suffix-$i"; done
    adb shell input keyevent KEYCODE_BACK
    sleep 1
  done 3< <(grep -vE '^\s*(#|$)' ci/scenes.txt)
}

# First launch, then follow a club so the personal parts of the app show.
adb shell am start -W -n $ACT > /dev/null
sleep 8
shot "launch"
link "plbox://debug/follow/3"
sleep 2

run_scenes ""

adb shell cmd uimode night yes
sleep 3
run_scenes "-dark"
adb shell cmd uimode night no

# A test goal: the heads-up alert, then the shade with the pinned live score.
demo notifications -e visible true
link "plbox://debug/testgoal"
sleep 2
shot "alert-headsup"
sleep 4
adb shell cmd statusbar expand-notifications
sleep 3
shot "alert-shade"
adb shell cmd statusbar collapse

adb logcat -d -s AndroidRuntime:E > "$OUT/crash.log" 2>/dev/null || true
ls -la "$OUT"
