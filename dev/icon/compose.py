#!/usr/bin/env python3
"""Compose Harvest Sweep's icon, banner and promo tile into release-art/ from the Blockbench renders in frames/
(2400 px, 24 px per model unit, transparent, one per frame of the loop at 60 fps; pose.json says how many).
Scene: build_scene.js (render.sh), textures and lettering: draw.lua (aseprite --batch).

  python3 dev/icon/compose.py [icon|banner|tile|stills|all]
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

import hoe

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
OUT = ROOT / "release-art"
SPR = HERE / "sprites"
CHIP = ROOT.parents[1] / "tools/Description-Kit/dev/sprites/promo/chip_server.png"
FRAMES = sorted((HERE / "frames").glob("frame_*.png"))
PLATE, INK, BORDER = "#37724F", "#12261A", "#28573D"
CENTRE = (1180, 1214)                    # render px that sits at the middle of the art
ICON_AT = (302, 210)
STILL = 0                                # rest pose
SWING = {}


def hexc(h):
    return (int(h[1:3], 16), int(h[3:5], 16), int(h[5:7], 16), 255)


def scaled(name, k):
    im = Image.open(SPR / f"{name}.png").convert("RGBA")
    return im.resize((im.width * k, im.height * k), Image.NEAREST)


def outlined(c, factor):
    """c with a round ink outline one model unit wide."""
    size, u = c.size, 24 // factor - 1
    alpha = np.array(c.getchannel("A")) > 127
    grown = np.zeros_like(alpha)
    pad = np.pad(alpha, u)
    h, w = alpha.shape
    for dy in range(-u, u + 1):
        for dx in range(-u, u + 1):
            if dx * dx + dy * dy <= u * u:
                grown |= pad[u + dy:u + dy + h, u + dx:u + dx + w]
    out = Image.new("RGBA", size, (0, 0, 0, 0))
    out.paste(Image.new("RGBA", size, hexc(INK)), (0, 0), Image.fromarray((grown * 255).astype(np.uint8)))
    out.alpha_composite(c)
    return out


def offset(factor, at):
    return at[0] - CENTRE[0] // factor, at[1] - CENTRE[1] // factor


def field(i, factor, size, at):
    """The rendered field of frame i, downsampled by an integer factor onto a canvas of `size` (CENTRE lands on `at`)."""
    im = Image.open(HERE / "frames" / f"frame_{i:03d}.png").convert("RGBA")
    c = Image.new("RGBA", size, (0, 0, 0, 0))
    c.paste(im.resize((im.width // factor, im.height // factor), Image.NEAREST), offset(factor, at))
    return outlined(c, factor)


def pose_at(t):
    f = t * SWING["samplesPerSecond"]
    p = SWING["poses"]
    k = min(int(f), len(p) - 1)
    k2 = min(k + 1, len(p) - 1)
    return [a + (b - a) * (f - k) for a, b in zip(p[k], p[k2])]


def grid(pose, factor, size, at):
    """The hoe's pixel grid over a canvas, anchored at the hand: cell size in px, origin, and the cell centres in
    units relative to the hand."""
    off = offset(factor, at)
    tx, ty = SWING["target"]
    hx = round(off[0] + ((pose[0] - tx) * 24 + 1200) / factor)
    hy = round(off[1] + ((ty - pose[1]) * 24 + 1200) / factor)
    cell = round(hoe.CELL * 24 / factor)
    ox, oy = hx % cell - cell, hy % cell - cell
    cols, rows = (size[0] - ox) // cell + 1, (size[1] - oy) // cell + 1
    xs = (ox + (np.arange(cols) + 0.5) * cell - hx) * factor / 24
    ys = -(oy + (np.arange(rows) + 0.5) * cell - hy) * factor / 24
    return cell, (ox, oy), xs, ys


def pixels(low, cell, origin, size):
    c = Image.new("RGBA", size, (0, 0, 0, 0))
    c.paste(low.resize((low.width * cell, low.height * cell), Image.NEAREST), origin)
    return c


def tool(i, factor, size, at):
    pose = pose_at(i / 60)
    cell, origin, xs, ys = grid(pose, factor, size, at)
    return outlined(pixels(Image.fromarray(hoe.paint(pose, xs, ys), "RGBA"), cell, origin, size), factor)


# the swing trail: outer width of each band (share of the blade strip) and its colour, widest first
BANDS = ((1.0, "#5FCDC4"), (0.72, "#9DEFE3"), (0.44, "#D4FFF6"), (0.18, "#FFFFFF"))
TAIL = 0.085     # seconds of blade path behind the blade during the strike
FADE = 0.17      # seconds the crescent takes to catch up with the blade after the stroke ends
# speed lines beside the crescent: (distance from the hand as a share of the blade's, where along the path they run)
LINES = ((1.15, 0.35, 0.85), (0.5, 0.25, 0.65))

STARS = (
    ("..w..", ".www.", "wwwww", ".www.", "..w.."),
    ("....w....", "....w....", "...www...", "..wwwww..", "wwwwwwwww", "..wwwww..", "...www...", "....w....", "....w...."),
    ("w...y...w", ".w..y..w.", "..w...w..", ".........", "yy.....yy", ".........", "..w...w..", ".w..y..w.", "w...y...w"),
    ("y.......y", ".........", ".........", ".........", ".........", ".........", ".........", ".........", "y.......y"),
)
PUFFS = (
    (".www.", "wwwww", "wwwcc", ".ccc."),
    ("..www....", ".wwwww.ww", "wwwwwwwww", "wwwwcwwcc", ".ccc.ccc."),
    (".ww....w.", "wwwc..wwc", ".cc....c.", "....wc...", "....c...."),
    ("w.......c", ".........", "...c.....", "......w.."),
)
PALETTE = {"w": "#FFFFFF", "y": "#FFE27A", "c": "#E4D9B8"}


def stamp(c, rows, cell, centre):
    """A hand-drawn effect sprite, upright, on the art's pixel grid."""
    d = ImageDraw.Draw(c)
    x0 = round(centre[0] / cell - len(rows[0]) / 2) * cell
    y0 = round(centre[1] / cell - len(rows) / 2) * cell
    for y, row in enumerate(rows):
        for x, k in enumerate(row):
            if k in PALETTE:
                d.rectangle((x0 + x * cell, y0 + y * cell, x0 + (x + 1) * cell - 1, y0 + (y + 1) * cell - 1),
                            fill=hexc(PALETTE[k]))


def screen(point, factor, at):
    off = offset(factor, at)
    tx, ty = SWING["target"]
    return off[0] + ((point[0] - tx) * 24 + 1200) / factor, off[1] + ((ty - point[1]) * 24 + 1200) / factor


def trail(i, factor, size, at):
    """The smear of the strike: a fat crescent along the path the blade has just swept, with speed lines, on the
    same pixel grid as the hoe (hard edges)."""
    t = i / 60
    s0, s1 = SWING["sweep"]
    out = Image.new("RGBA", size, (0, 0, 0, 0))
    if t <= s0 + 0.008 or t >= s1 + FADE:
        return out
    head = min(t, s1)
    start = max(s0, head - TAIL) if t <= s1 else s1 - TAIL + ((t - s1) / FADE) ** 0.8 * TAIL
    if head - start < 0.006:
        return out
    now = pose_at(head)
    cell, origin, xs, ys = grid(now, factor, size, at)
    low = Image.new("RGBA", (len(xs), len(ys)), (0, 0, 0, 0))
    d = ImageDraw.Draw(low)
    poses = [pose_at(start + (head - start) * k / 48) for k in range(49)]
    to_low = lambda p: ((p[0] - now[0] - xs[0]) / hoe.CELL, (ys[0] - p[1] + now[1]) / hoe.CELL)
    for width, colour in BANDS:
        outer, inner = [], []
        for k, pose in enumerate(poses):
            o, n = hoe.to_screen(pose, 1.04), hoe.to_screen(pose, 0.68)
            w = width * (k / 48) ** 0.75
            outer.append(to_low(o))
            inner.append(to_low((o[0] + (n[0] - o[0]) * w, o[1] + (n[1] - o[1]) * w)))
        d.polygon(outer + inner[::-1], fill=hexc(colour))
    for reach, a, b in LINES:
        pts = [to_low(hoe.to_screen(poses[k], reach)) for k in range(int(a * 48), int(b * 48) + 1)]
        d.line(pts, fill=hexc("#FFFFFF"), width=1)
    return pixels(low, cell, origin, size)


def inside(point, size, margin):
    return tuple(min(max(v, margin), s - margin) for v, s in zip(point, size))


def effects(i, factor, size, at):
    """The glint on the cocked blade, the burst where the swing lands and the dust it kicks up."""
    t = i / 60
    s0, s1 = SWING["sweep"]
    out = Image.new("RGBA", size, (0, 0, 0, 0))
    cell = round(hoe.CELL * 24 / factor)
    g = int((t - (s0 - 0.12)) / 0.033)
    if t >= s0 - 0.12 and g < 4:
        stamp(out, STARS[(0, 1, 1, 0)[g]], cell, screen(hoe.to_screen(pose_at(s0 - 0.12), 1.16), factor, at))
    hit = s1 - 0.05
    if hit <= t:
        k = int((t - hit) / 0.075)
        if k < 4:
            tip = hoe.to_screen(pose_at(s1), 0.9)
            for side, lift in ((-1, 0.0), (1, 2.0)):
                point = screen((tip[0] + side * (5 + 3.0 * k), tip[1] - 5 + lift + 0.8 * k), factor, at)
                x, y = inside(point, size, cell * 6)
                stamp(out, PUFFS[k], cell, (x + side * cell * k, y))
    return out


# the jolt of the field when the blade lands, in hoe grid cells (down is positive), per frame from the first cut
SHAKE = (1, 1, 1, -1, -1, 0, 1, 1)


def shake(i, factor):
    k = i - round((SWING["sweep"][0] + 0.05) * 60)
    return SHAKE[k] * round(hoe.CELL * 24 / factor) // 2 if 0 <= k < len(SHAKE) else 0


def art(i, factor, size, at):
    out = field(i, factor, size, (at[0], at[1] + shake(i, factor)))
    out.alpha_composite(trail(i, factor, size, at))
    out.alpha_composite(tool(i, factor, size, at))
    out.alpha_composite(effects(i, factor, size, at))
    return out


def corner_mask(w, h, grid, cut):
    gw, gh = w // grid, h // grid
    m = Image.new("L", (gw, gh), 255)
    for row, n in enumerate(cut):
        for x in range(n):
            for p in ((x, row), (gw - 1 - x, row), (x, gh - 1 - row), (gw - 1 - x, gh - 1 - row)):
                m.putpixel(p, 0)
    return m.resize((w, h), Image.NEAREST)


def icon_one(i):
    c = scaled("bg_icon", 8)
    c.alpha_composite(art(i, 3, (512, 512), ICON_AT))
    return c


def banner_back():
    c = scaled("bg_banner", 8)
    c.alpha_composite(scaled("title_harvest", 8), (168, 96))
    c.alpha_composite(scaled("title_sweep", 8), (168, 216))
    c.alpha_composite(scaled("tagline", 6), (170, 362))
    return c


def banner_one(back, i):
    c = back.copy()
    c.alpha_composite(art(i, 3, (1536, 512), (1222, 206)))
    c.putalpha(corner_mask(1536, 512, 8, (4, 2, 1, 1)))
    return c


def tile_back():
    c = Image.new("RGBA", (768, 352), hexc(PLATE))
    d = ImageDraw.Draw(c)
    d.rectangle((0, 0, 767, 351), outline=hexc(INK), width=4)
    d.rectangle((4, 4, 763, 347), outline=hexc(BORDER), width=4)
    d.ellipse((44, 194, 272, 260), fill=hexc(BORDER))
    c.alpha_composite(scaled("title_harvest", 4), (304, 40))
    c.alpha_composite(scaled("title_sweep", 4), (304, 100))
    c.alpha_composite(scaled("tagline", 3), (304, 180))
    chip = Image.open(CHIP).convert("RGBA")
    chip = chip.resize((chip.width * 3, chip.height * 3), Image.NEAREST)
    d.rectangle((304, 236, 304 + chip.width + 24, 236 + chip.height + 20), fill=hexc("#23422F"), outline=hexc(INK), width=4)
    c.alpha_composite(chip, (316, 246))
    return c


def tile_one(back, i):
    c = back.copy()
    c.alpha_composite(art(i, 6, (296, 336), (172, 141)), (8, 8))
    c.putalpha(corner_mask(768, 352, 4, (3, 2, 1)))
    return c


def webp(frames, path):
    dur = [round((i + 1) * 1000 / 60) - round(i * 1000 / 60) for i in range(len(frames))]
    path.parent.mkdir(parents=True, exist_ok=True)
    frames[0].save(path, save_all=True, append_images=frames[1:], duration=dur, loop=0, lossless=True, quality=100,
                   method=6, exact=True)
    print(f"{path.relative_to(ROOT)}: {path.stat().st_size / 1024:.0f} KiB, {len(frames)} frames")


def sheet(frames, path, cols=8, step=4, width=300):
    ims = frames[::step]
    h = ims[0].height * width // ims[0].width
    s = Image.new("RGBA", (cols * width, -(-len(ims) // cols) * h), (20, 20, 30, 255))
    for k, im in enumerate(ims):
        s.paste(im.resize((width, h), Image.LANCZOS), ((k % cols) * width, (k // cols) * h))
    s.save(path)


def load():
    SWING.update(json.loads((HERE / "pose.json").read_text()))


def stills():
    for d in ("icon", "banner", "promo-tile"):
        (OUT / d).mkdir(parents=True, exist_ok=True)
    icon = icon_one(STILL)
    icon.save(OUT / "icon/icon-512.png", optimize=True)
    icon.resize((128, 128), Image.LANCZOS).save(OUT / "icon/icon-128.png", optimize=True)
    banner_one(banner_back(), STILL).save(OUT / "banner/banner.png", optimize=True)
    tile_one(tile_back(), STILL).save(OUT / "promo-tile/promo-tile.png", optimize=True)


def main(what):
    load()
    n = SWING["frames"]
    assert len(FRAMES) == n, f"{len(FRAMES)} frames in dev/icon/frames, expected {n}: run render.sh"
    stills()
    work = HERE / "frames"
    if what in ("icon", "all"):
        fr = [icon_one(i) for i in range(n)]
        webp([f.resize((256, 256), Image.NEAREST) for f in fr], OUT / "icon/icon-animated-60fps.webp")
        sheet(fr, work / "sheet-icon.png")
    if what in ("banner", "all"):
        back = banner_back()
        fr = [banner_one(back, i) for i in range(n)]
        webp(fr, OUT / "banner/banner-animated-60fps.webp")
        sheet(fr, work / "sheet-banner.png", cols=4, step=6, width=500)
    if what in ("tile", "all"):
        back = tile_back()
        webp([tile_one(back, i) for i in range(n)], OUT / "promo-tile/promo-tile-60fps.webp")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "all")
