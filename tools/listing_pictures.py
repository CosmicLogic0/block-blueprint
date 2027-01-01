#!/usr/bin/env python3
"""Draws the mod loaders and Minecraft versions on the CurseForge cover and banner.

After adding a Minecraft version: python3 tools/listing_pictures.py 26.4.1
(the newest version; the oldest is OLDEST below). Then put both pictures on the CurseForge page.
"""
import os, sys
from PIL import Image, ImageDraw, ImageFont
OLDEST = '1.15.2'
LOADERS = 'Fabric · Quilt · Forge · NeoForge'
D = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'docs', 'images')
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
# name, output, label box in the base picture (x0, y0, x1, y1), text size, left margin, corner
PICS = [('cover.png', 'cover-1920x1080.png', (100, 840, 905, 913), 34, 26, 14),
        ('banner.png', 'banner-850.png', (135, 172, 514, 200), 13, 10, 5)]
newest = sys.argv[1]
for base, out, (x0, y0, x1, y1), size, pad, rad in PICS:
    im = Image.open(os.path.join(D, 'base', base)).convert('RGB')
    S = 4                                                       # drawn 4x bigger, then shrunk, for smooth edges
    f = ImageFont.truetype(FONT, size * S)
    text = f'{LOADERS}  ·  {OLDEST} – {newest}'
    w = max(x1 - x0, round(f.getlength(text) / S) + 2 * pad)    # always covers the old label
    h = y1 - y0
    lab = Image.new('RGBA', (w * S, h * S), (0, 0, 0, 0)); d = ImageDraw.Draw(lab)
    d.rounded_rectangle((0, 0, w * S - 1, h * S - 1), rad * S, fill=(60, 140, 40, 255))
    d.text((w * S / 2, h * S / 2), text, font=f, fill='white', anchor='mm')
    lab = lab.resize((w, h), Image.LANCZOS)
    im.paste(lab, (x0, y0), lab)
    im.save(os.path.join(D, out), optimize=True); print(out, text, 'label ends at', x0 + w)
