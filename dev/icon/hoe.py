"""The hoe: the 16 px item sprite (sprites/hoe_item.png, from draw.lua) turned about its hand for every frame.
At the rest pose it is the sprite itself, pixel for pixel; while turning it is resampled on a grid of half its own
pixels, anchored at the hand, so the pixels stay square and upright.

Screen coordinates (from build_scene.js): x right, y up, in model units;
pose = (hand x, hand y, phi ccw from straight up of the stick, tau lean away from the viewer,
bend of the blade end against the hand in degrees, stretch along the stick)."""
import math
from pathlib import Path

import numpy as np
from PIL import Image

PIXEL = 1.5                  # model units per sprite pixel
CELL = PIXEL / 2             # grid the turned sprite is painted on
HAND = (3.0, 14.0)           # sprite pixel coordinates of the grip (x right, y down)
REST_PHI = -45.0             # the stick's angle in the drawn sprite
TIP = (7.0, 1.5)             # front end of the blade
LENGTH = math.hypot(TIP[0] - HAND[0], HAND[1] - TIP[1]) * PIXEL
AXIS = (math.sqrt(0.5), math.sqrt(0.5))      # the stick in the drawn sprite (y up)

SPRITE = np.array(Image.open(Path(__file__).parent / "sprites/hoe_item.png").convert("RGBA"))
COLOURS = sorted({tuple(p) for p in SPRITE.reshape(-1, 4) if p[3] > 0})
INDEX = np.full(SPRITE.shape[:2], -1, np.int16)
for _k, _c in enumerate(COLOURS):
    INDEX[(SPRITE == _c).all(axis=2)] = _k


def turn(pose, r):
    """How far (radians) a point r units from the hand is turned: the rubber handle bends more toward the blade."""
    return np.radians(pose[2] - REST_PHI + pose[4] * np.minimum(r / LENGTH, 1.15) ** 2)


def stretched(x, y, along, across):
    a, b = x * AXIS[0] + y * AXIS[1], -x * AXIS[1] + y * AXIS[0]
    a, b = a * along, b * across
    return a * AXIS[0] - b * AXIS[1], a * AXIS[1] + b * AXIS[0]


def to_screen(pose, reach=1.0):
    """Where the blade's front end is, at `reach` times its distance from the hand."""
    hx, hy, tau, k = pose[0], pose[1], pose[3], pose[5]
    x, y = stretched((TIP[0] - HAND[0]) * PIXEL, (HAND[1] - TIP[1]) * PIXEL, k, 1 / math.sqrt(k))
    t = float(turn(pose, math.hypot(x, y)))
    x, y = x * reach, y * reach
    return hx + x * math.cos(t) - y * math.sin(t), hy + (x * math.sin(t) + y * math.cos(t)) * math.cos(math.radians(tau))


def paint(pose, xs, ys):
    """RGBA array for the cells centred at xs (columns) x ys (rows, top first), in units relative to the hand."""
    tau, k = pose[3], pose[5]
    votes = np.zeros((len(COLOURS), len(ys), len(xs)), np.int8)
    for ox in (-CELL / 3, 0.0, CELL / 3):
        for oy in (-CELL / 3, 0.0, CELL / 3):
            dx, dy = np.broadcast_arrays(xs[None, :] + ox, (ys[:, None] + oy) / math.cos(math.radians(tau)))
            t = turn(pose, np.hypot(dx, dy))
            c, s = np.cos(t), np.sin(t)
            x, y = stretched(dx * c + dy * s, -dx * s + dy * c, 1 / k, math.sqrt(k))
            sx = np.floor(HAND[0] + x / PIXEL).astype(int)
            sy = np.floor(HAND[1] - y / PIXEL).astype(int)
            ok = (sx >= 0) & (sx < 16) & (sy >= 0) & (sy < 16)
            hit = np.where(ok, INDEX[sy.clip(0, 15), sx.clip(0, 15)], -1)
            for n in range(len(COLOURS)):
                votes[n] += hit == n
    covered = votes.sum(axis=0) >= 5
    out = np.array(COLOURS, np.uint8)[votes.argmax(axis=0)]
    out[~covered] = 0
    return out
