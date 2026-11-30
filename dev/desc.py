#!/usr/bin/env python3
"""Section titles and divider for this mod only (the kit's make_assets.py --install rewrites every project).
Lettering first: aseprite --batch with PACK_ONLY="harvest_sweep" in tools/Description-Kit/dev/draw_sprites.lua.
Writes docs/desc/ (README images) and copies them with the banner to docs/ and release-art/description/."""
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT.parents[1] / "tools/Description-Kit/dev"))
import make_assets as M  # noqa: E402

KEY = "harvest_sweep"
pack = M.PACKS[KEY]
for folder in (ROOT / "docs/desc", ROOT / "release-art/description"):
    folder.mkdir(parents=True, exist_ok=True)
    for title in pack["titles"] + ["More from Profet"]:
        slug = M.slug(title)
        M.up(M.compose_title(KEY, pack, slug)[0]).save(folder / f"title-{slug}.webp", lossless=True, quality=100, method=6, exact=True)
    M.up(M.compose_divider(KEY, pack)[0]).save(folder / "divider.webp", lossless=True, quality=100, method=6, exact=True)
shutil.copy2(ROOT / "release-art/banner/banner-animated-60fps.webp", ROOT / "docs/banner.webp")
print("docs/desc, release-art/description, docs/banner.webp written")
