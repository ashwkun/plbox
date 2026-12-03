#!/bin/bash
# Turns emulator screen recordings into frame strips a reviewer can read as images:
#   ci/strips.sh <dir with clip-*.mp4>   ->   <dir>/strip-<name>-<n>.png
# Each strip is 8 frames side by side (10 fps, 270 px wide), so 0.8 s of motion per image;
# a frame's timestamp is printed in its corner.
set -eu
dir=$1
for f in "$dir"/clip-*.mp4; do
  [ -e "$f" ] || continue
  name=$(basename "$f" .mp4 | sed 's/^clip-//')
  rm -f "$dir"/strip-"$name"-*.png
  ffmpeg -loglevel error -i "$f" \
    -vf "fps=10,scale=270:-1,drawtext=text='%{pts\:hms}':x=6:y=6:fontsize=16:fontcolor=white:box=1:boxcolor=black@0.6,tile=8x1:padding=4:color=white" \
    "$dir/strip-$name-%02d.png"
  echo "$name: $(ls "$dir"/strip-"$name"-*.png | wc -l) strips"
done
