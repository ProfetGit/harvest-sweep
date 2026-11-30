#!/usr/bin/env python3
"""Review strip of composed icon frames: strip.py FIRST LAST STEP [COLUMNS] -> review/strip.png"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

import compose as C

C.load()
first, last, step = map(int, sys.argv[1:4])
cols = int(sys.argv[4]) if len(sys.argv) > 4 else 6
ids = list(range(first, last, step))
sheet = Image.new("RGBA", (cols * 260, -(-len(ids) // cols) * 260), (20, 20, 20, 255))
draw = ImageDraw.Draw(sheet)
for n, i in enumerate(ids):
    x, y = (n % cols) * 260, (n // cols) * 260
    sheet.paste(C.icon_one(i).resize((256, 256), Image.NEAREST), (x, y))
    draw.text((x + 4, y + 4), str(i), fill="white", font_size=16)
(Path(__file__).parent / "review").mkdir(exist_ok=True)
sheet.save(Path(__file__).parent / "review" / "strip.png")
