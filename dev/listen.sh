#!/bin/sh
# Feel check 2, the sound part (PRD 13): plays the stalks scene (three netherite sweeps of ripe wheat at golden hour) in the
# off-screen test client with the master volume up, so the sweep thump, the crop-break sounds and the pickups come out of the
# speakers. The window is invisible; the frames of each sweep land in $OUT/frames. Tests run muted, this is the one script that is not.
# usage: dev/listen.sh [scenes]   (default: stalks; "stalks,beat" plays the Haste/Fatigue sweeps as well)
set -e
HERE=$(cd "$(dirname "$0")/.." && pwd)
WS=$(cd "$HERE/../.." && pwd)
VER=$(sed -n 's/^mod.version=//p' "$HERE/gradle.properties")
JAR="$HERE/versions/26.3-fabric/build/libs/harvestsweep-$VER+26.3-fabric.jar"
[ -f "$JAR" ] || { echo "build first: ./gradlew :26.3-fabric:build"; exit 1; }
PROFILE="$HOME/.local/share/ModrinthApp/profiles/Fabric 26.3"
OUT="${OUT:-/tmp/hs-listen}"
SHADER=$(ls "$PROFILE"/shaderpacks/*.zip | head -1)
exec python3 "$WS/tools/ModTest/client.py" 26.3 fabric "$OUT/out" --game "$OUT/game" --jar "$JAR" --fabric-api \
  --mod "$(ls "$PROFILE"/mods/sodium-*.jar | head -1)" --mod "$(ls "$PROFILE"/mods/iris-*.jar | head -1)" \
  --shaders "$SHADER" --opt volume=1.0 --opt fps=60 --opt render_distance=6 --user Farmer --width 1280 --height 720 \
  -D "harvestsweep.selftest=$OUT/out" -D harvestsweep.selftest.mode=full -D "harvestsweep.selftest.scenes=${1:-stalks}" --timeout 300
