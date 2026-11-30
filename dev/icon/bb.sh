#!/bin/sh
# usage: dev/icon/bb.sh "<js>"  (runs in the Harvest Sweep tab, tab uuid in .tab)
cd "$(dirname "$0")/../../../.." && exec python3 tools/Assets/bb.py eval "window.HS_ICON_DIR='$PWD/mods/HarvestSweep/dev/icon/'; $1" --owner harvestsweep-art --tab "$(cat mods/HarvestSweep/dev/icon/.tab)" --hold 900
