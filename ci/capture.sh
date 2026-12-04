#!/bin/bash
# Walks the app on a running emulator and saves what it sees to shots/:
#   1. live data:      ci/scenes.txt  -> <name>[-dark][-N].png (+ .xml UI dumps)
#   2. replayed match: ci/replay.txt  -> r-<scene>-<name>[-N].png  (recorded match states)
#   3. motion clips:   clip-<name>.mp4 (screen recordings of interactions, for frame strips)
#   4. notifications:  alert-headsup.png, alert-shade.png
# Called by .github/workflows/emulator.yml.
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

link() { adb shell am start -n $ACT -a android.intent.action.VIEW -d "\"$1\"" > /dev/null; }
# Play a replay scene (or "off") and wait until the app logs that every open screen has reloaded for it
# (PlboxApp.replay: clock pinned, caches dropped, view-models reloaded, network quiet).
replay() {
  adb logcat -c
  link "plbox://debug/replay/$1"
  for _ in $(seq 1 80); do
    adb logcat -d -s plbox:I 2>/dev/null | grep -q "scene ready: $1" && return 0
    sleep 0.5
  done
  echo "replay: '$1' never reported ready"
}
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 && adb pull /sdcard/ui.xml "$1" > /dev/null 2>&1; }
shot() {
  adb exec-out screencap -p > "$OUT/$1.png"
  dump "$OUT/$1.xml"
}
scroll() { adb shell input swipe $((W/2)) $((H*3/4)) $((W/2)) $((H/4)) 450; sleep 2; }
swipe_left() { adb shell input swipe $((W*5/6)) $((H/2)) $((W/6)) $((H/2)) 250; }

# Dump the UI, retrying: uiautomator can refuse while a live screen animates ("could not get idle state").
dump_retry() {
  for _ in 1 2 3 4 5; do
    adb shell rm -f /sdcard/ui.xml > /dev/null 2>&1
    dump "$1" && grep -q '<node' "$1" 2> /dev/null && return 0
    sleep 1
  done
  return 1
}
# Whether a node with this resource-id (Compose testTag) is on screen now.
on_screen() { dump_retry /tmp/on.xml && grep -q "resource-id=\"[^\"]*$1\"" /tmp/on.xml; }

# Tap the first node whose resource-id (Compose testTag) or text matches. Returns 1 if none. An optional second
# argument is where to tap down the node, as a fraction of its height (default 0.5, the centre).
tap() {
  dump_retry /tmp/tap.xml || { echo "tap: no UI dump"; return 1; }
  local xy
  xy=$(python3 - "$1" "${2:-0.5}" <<'EOF'
import re, sys
want = sys.argv[1]
at = float(sys.argv[2])
xml = open('/tmp/tap.xml', encoding='utf-8', errors='ignore').read()
for node in re.finditer(r'<node [^>]*>', xml):
    n = node.group(0)
    rid = re.search(r'resource-id="([^"]*)"', n).group(1)
    text = re.search(r'text="([^"]*)"', n).group(1)
    desc = re.search(r'content-desc="([^"]*)"', n).group(1)
    if want in (rid, text, desc) or rid.endswith('/' + want):
        x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups())
        if x2 > x1 and y2 > y1:
            print((x1 + x2) // 2, int(y1 + (y2 - y1) * at))
            break
EOF
)
  [ -n "$xy" ] || { echo "tap: '$1' not found"; return 1; }
  adb shell input tap $xy
}

run_scenes() {
  local file=$1 prefix=$2 suffix=$3
  # Read on fd 3: adb would otherwise swallow the rest of the list from stdin.
  while IFS='|' read -r name url pages <&3; do
    name=$(echo $name); url=$(echo $url); pages=$(echo ${pages:-0})
    link "$url"
    sleep 6
    shot "$prefix$name$suffix"
    for i in $(seq 1 "$pages"); do scroll; shot "$prefix$name$suffix-$i"; done
    adb shell input keyevent KEYCODE_BACK
    sleep 1
  done 3< <(grep -vE '^\s*(#|$)' "$file")
}

# Record the screen while running a few steps: clip <name> <seconds> <command...>
clip() {
  local name=$1 secs=$2; shift 2
  adb shell screenrecord --time-limit "$secs" --bit-rate 6000000 /sdcard/clip.mp4 &
  local rec=$!
  sleep 1
  "$@"
  wait $rec
  adb pull /sdcard/clip.mp4 "$OUT/clip-$name.mp4" > /dev/null 2>&1
}

# ---- 1. Live data -------------------------------------------------------------------------------
adb shell am start -W -n $ACT > /dev/null
sleep 8
shot "launch"
link "plbox://debug/follow/3"
sleep 2
run_scenes ci/scenes.txt "" ""

adb shell cmd uimode night yes
sleep 3
run_scenes ci/scenes.txt "" "-dark"
adb shell cmd uimode night no
sleep 2

# ---- 2. Replayed match states (Spurs v Fulham, 3 Dec 2026) --------------------------------------
link "plbox://debug/follow/6"
for scene in $(grep -vE '^\s*(#|$)' ci/replay-scenes.txt); do
  replay "$scene"
  run_scenes ci/replay.txt "r-$scene-" ""
done
# One dark pass over the live state.
adb shell cmd uimode night yes
sleep 3
replay live2
run_scenes ci/replay.txt "r-live2-" "-dark"
adb shell cmd uimode night no
sleep 2

# ---- 3. Motion ----------------------------------------------------------------------------------
# Today's focus card (testTag focus-card) opens the match centre (testTag match-screen), then back.
# The tap lands in the card's score strip (its top tenth), clear of the panels' own crest and player targets.
open_and_back() { tap focus-card 0.1 && sleep 4 && adb shell input keyevent KEYCODE_BACK && sleep 3; }
# A dry run before recording (A30): the clip is only recorded once the tap is known to open the match centre,
# so a miss fails loudly instead of recording seconds of an unchanged Today.
open_match_ready() {
  tap focus-card 0.1 || return 1
  for _ in 1 2 3 4 5 6; do
    sleep 1
    on_screen match-screen && { adb shell input keyevent KEYCODE_BACK; sleep 3; return 0; }
  done
  return 1
}
tabs_tour() { for t in nav-matches nav-table nav-stats nav-news nav-today; do tap $t; sleep 2; done; }
match_tabs() { link "plbox://match/2645324"; sleep 4; for i in 1 2 3; do swipe_left; sleep 2; done; }
goal_change() {
  # The score changes under an open match centre: before -> after a goal.
  replay goal-before
  link "plbox://match/2645324"; sleep 5
  link "plbox://debug/replay/goal-after"; sleep 25
}
# A table row expands first; its "Open <club>" button (club-row) then opens the Club page.
table_tour() { scroll; tap table-row; sleep 2; tap club-row; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 2; }
replay live2
link "plbox://tab/today"; sleep 5
if open_match_ready; then
  clip open-match 12 open_and_back
else
  echo "open-match: tapping the focus card did not open the match centre; clip not recorded" | tee "$OUT/clip-open-match.FAILED"
fi
clip tabs 14 tabs_tour
clip match-tabs 14 match_tabs
adb shell input keyevent KEYCODE_BACK
link "plbox://tab/table"; sleep 4
clip table 12 table_tour
# Harmless if the goal scenes aren't in this build: the replay link is then ignored.
clip goal 34 goal_change
adb shell input keyevent KEYCODE_BACK
replay off

# ---- 4. Notifications ---------------------------------------------------------------------------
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
