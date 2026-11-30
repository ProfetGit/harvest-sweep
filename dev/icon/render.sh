#!/bin/sh
# re-eval the scene, rebuild, re-render all frames and check the loop seam
set -e
D="$(cd "$(dirname "$0")" && pwd)"
rm -rf "$D/frames" "$D/seam"
"$D/bb.sh" "eval(require('fs').readFileSync('$D/build_scene.js','utf8')); window.HSW=HSW; HSW.loadTextures()"
sleep 1
"$D/bb.sh" "[HSW.build(), HSW.animate(), (HSW.ZOOM.v=0.6, HSW.camera(), HSW.scaleSweep()), HSW.swing()].join(' | ')"
for r in "0,37" "38,75" "76,112" "113,149"; do "$D/bb.sh" "HSW.render($r)"; done
"$D/bb.sh" "HSW.render(150,150,2400,'$D/seam/')"
"$D/bb.sh" "Codecs.project.write(Codecs.project.compile(), '$D/harvestsweep_icon.bbmodel'); 'saved'"
python3 -c "
from PIL import Image
a = Image.open('$D/frames/frame_000.png').convert('RGBA'); b = Image.open('$D/seam/frame_150.png').convert('RGBA')
print('loop seam identical:', a.tobytes() == b.tobytes())"
rm -rf "$D/seam"
