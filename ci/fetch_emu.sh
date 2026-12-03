#!/bin/bash
# Fetches the latest emulator captures from the ci-shots branch into <out dir>, makes motion
# frame strips from the screen recordings, and writes an index.
#   ci/fetch_emu.sh <out dir>
set -eu
OUT=${1:?out dir}
cd "$(dirname "$0")/.."
mkdir -p "$OUT"
git fetch -q origin ci-shots
git archive FETCH_HEAD | tar -x -C "$OUT"
bash ci/strips.sh "$OUT" || true
{
  echo "# Emulator captures (Pixel 7 image, 1080x2400) from commit $(cat "$OUT/SOURCE_SHA" 2>/dev/null)"
  echo
  echo "## Screens (live data): $(cd "$OUT" && ls *.png 2>/dev/null | grep -vE '^(r-|strip-|alert-)' | tr '\n' ' ')"
  echo
  echo "## Replayed match states (r-<scene>-<screen>): $(cd "$OUT" && ls r-*.png 2>/dev/null | tr '\n' ' ')"
  echo
  echo "## Notifications: $(cd "$OUT" && ls alert-*.png 2>/dev/null | tr '\n' ' ')"
  echo
  echo "## Motion strips (8 frames at 10 fps per image, left to right): $(cd "$OUT" && ls strip-*.png 2>/dev/null | tr '\n' ' ')"
  echo
  echo "## Crash log"
  cat "$OUT/crash.log" 2>/dev/null | head -40
} > "$OUT/index.md"
cat "$OUT/index.md" | head -30
