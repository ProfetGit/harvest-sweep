#!/usr/bin/env python3
"""M3 Flashback check (PRD 13): re-renders the replay of dev/showcase/hs_sweep.json from an orbit camera.
The replay has no hand: if stalks fall in this video, the sweep payload was recorded and replayed through the mod's receiver."""
import sys
from pathlib import Path

FB = Path.home() / ".claude/skills/pack-showcase/scripts/flashback"
sys.path[:0] = [str(FB), str(FB.parent)]
import showcase as S  # noqa: E402
import cam  # noqa: E402
from recipes import Reel  # noqa: E402

ROOT = Path.home() / "Projects/Minecraft Datapacks/media/Showcase"
S.set_root(ROOT)
reel = Reel(ROOT / "out/hs_sweep/hs_sweep.replay.zip", ROOT / "out/hs_sweep/reshoot")
c, f = cam.orbit((-146.0, 93.0, -287.0), 9, 3, (-60, 20), reel.span(), fov=60)
reel.video("orbit", c, f, size=(1280, 720), fps=60)
print({k: ("ok" if v["ok"] else v["error"]) for k, v in reel.run().items()})
