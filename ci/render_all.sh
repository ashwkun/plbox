#!/bin/bash
# Renders every screen with the Robolectric harness (ShotsTest) in batches, then crops the tall
# canvases into ~2400 px chunks that are easy to read, skipping blank ones, and writes an index.
#   ci/render_all.sh <out dir> [batches file]   (default batches: ci/render-batches.txt)
# Batch line: name | screens | scenes | themes | follow [| height in dp, default 2400]
set -u
OUT=${1:?out dir}
BATCHES=${2:-ci/render-batches.txt}
cd "$(dirname "$0")/.."
mkdir -p "$OUT/raw" "$OUT/chunks"
fail=0
while IFS='|' read -r name screens scenes themes follow height <&3; do
  name=$(echo $name); screens=$(echo $screens); scenes=$(echo $scenes); themes=$(echo $themes); follow=$(echo $follow); height=$(echo ${height:-})
  mkdir -p "$OUT/raw/$name"
  echo "== $name: $screens | $scenes | $themes | follow=${follow:-none}"
  ./gradlew :app:testDebugUnitTest --tests '*ShotsTest*' -q \
    -Dplbox.shots="$OUT/raw/$name" -Dplbox.screens="$screens" -Dplbox.scenes="$scenes" \
    -Dplbox.themes="$themes" -Dplbox.follow="$follow" -Dplbox.insets=true ${height:+-Dplbox.height=$height} 2>&1 \
    | grep -vE 'JAVA_TOOL_OPTIONS|_JAVA_OPTIONS|^w:' | tail -5 || fail=1
done 3< <(grep -vE '^\s*(#|$)' "$BATCHES")

python3 - "$OUT" <<'EOF'
import os, sys
from PIL import Image, ImageStat
out = sys.argv[1]
index = {}
for batch in sorted(os.listdir(f'{out}/raw')):
    for f in sorted(os.listdir(f'{out}/raw/{batch}')):
        if not f.endswith('.png'):
            continue
        im = Image.open(f'{out}/raw/{batch}/{f}').convert('RGB')
        w, h = im.size
        step, i, parts = 2400, 0, []
        for top in range(0, h, step):
            chunk = im.crop((0, top, w, min(h, top + step)))
            # Skip chunks that are (almost) one flat colour: empty canvas below the content.
            if max(ImageStat.Stat(chunk).stddev) < 3 and top > 0:
                continue
            name = f"{batch}--{f[:-4]}--{i}.png"
            chunk.save(f'{out}/chunks/{name}')
            parts.append(name)
            i += 1
        index.setdefault(f[:-4].split('-')[0], []).append((batch, f, parts))
with open(f'{out}/index.md', 'w') as fh:
    fh.write(f'# Renders in {out}/chunks (Robolectric, 412 dp wide at xhdpi; tall pages split into ~1200 dp chunks)\n\n')
    for screen in sorted(index):
        fh.write(f'## {screen}\n')
        for batch, f, parts in index[screen]:
            fh.write(f'- {batch}/{f}: ' + ', '.join(parts) + '\n')
        fh.write('\n')
print(open(f'{out}/index.md').read()[:3000])
EOF
exit $fail
