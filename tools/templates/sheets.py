#!/usr/bin/env python3
"""
Contact sheets of every template, for looking them over: a small 3D picture of each build with its name.
python3 tools/templates/sheets.py <out dir> [per sheet]
"""
import sys, re, pathlib, csv, nbtlib, numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCHEM = ROOT / 'renderer/templates/schem'
COLORS = {}
for line in open(ROOT / 'fabric-mod/src/main/resources/assets/buildblueprint/tables/block-colors.txt'):
    if line.startswith('#') or not line.strip(): continue
    n, c = line.split('\t')[:2]; COLORS[n.split(':')[-1]] = tuple(int(c[i:i + 2], 16) for i in (1, 3, 5))
EXTRA = {'water': (60, 90, 200), 'lava': (220, 100, 20), 'glass': (190, 220, 230), 'grass_block': (95, 160, 60), 'dirt_path': (150, 120, 70),
         'farmland': (110, 75, 45), 'torch': (250, 200, 80), 'lantern': (250, 200, 80), 'leaves': (60, 120, 40), 'vine': (60, 120, 40),
         'hay_block': (200, 170, 40), 'chest': (160, 110, 50), 'bed': (180, 40, 40), 'door': (140, 100, 60), 'glowstone': (250, 220, 120),
         'iron_bars': (120, 120, 120), 'chain': (80, 80, 90), 'snow': (240, 245, 250), 'ice': (150, 180, 240), 'flower_pot': (120, 70, 50)}
SKIP = {'air', 'cave_air', 'void_air', 'structure_void', 'jigsaw', 'barrier', 'light', 'structure_block'}

def color(n):
    if n in COLORS: return COLORS[n]
    for k, v in EXTRA.items():
        if k in n: return v
    base = re.sub(r'_(stairs|slab|wall|fence_gate|fence|button|pressure_plate|trapdoor|door|sign|hanging_sign|wall_sign|carpet|pane|log|wood|stem)$', '', n)
    for cand in (base, base + 's', base + '_planks', base + '_block', base.replace('stripped_', '') + '_planks', base.replace('brick', 'bricks')):
        if cand in COLORS: return COLORS[cand]
    for k, v in COLORS.items():
        if base and (k.startswith(base) or base.startswith(k)): return v
    return (140, 140, 140)

def render(p, px=200):
    t = nbtlib.load(p)
    pal = t['palette'] if 'palette' in t else t['palettes'][0]
    names = [str(b.get('Name', b.get('id'))).split(':')[-1] for b in pal]
    w, h, d = (int(v) for v in t['size'])
    grid = {}
    for b in t['blocks']:
        n = names[int(b['state'])]
        if n in SKIP: continue
        grid[tuple(int(v) for v in b['pos'])] = color(n)
    if not grid: return Image.new('RGB', (px, px), (30, 30, 30)), 0
    s = max(2.0, min(12.0, px / (w + d) * 1.7, px / (h * 1.15 + (w + d) * 0.55)))
    img = Image.new('RGB', (px, px), (32, 34, 40)); dr = ImageDraw.Draw(img)
    # isometric: x to the right-down, z to the left-down, y up
    def P(x, y, z): return ((x - z) * s * 0.866, (x + z) * s * 0.5 - y * s)
    pts = [P(x, y, z) for x in (0, w) for y in (0, h) for z in (0, d)]
    minx = min(q[0] for q in pts); maxx = max(q[0] for q in pts); miny = min(q[1] for q in pts); maxy = max(q[1] for q in pts)
    ox = (px - (maxx - minx)) / 2 - minx; oy = (px - (maxy - miny)) / 2 - miny
    for (x, y, z) in sorted(grid, key=lambda q: (q[0] + q[2], q[1], q[0])):
        c = grid[(x, y, z)]
        top = (x, y + 1, z) not in grid; right = (x + 1, y, z) not in grid; left = (x, y, z + 1) not in grid
        if not (top or right or left): continue
        def poly(cs, col):
            dr.polygon([(P(*q)[0] + ox, P(*q)[1] + oy) for q in cs], fill=col)
        if top: poly([(x, y + 1, z), (x + 1, y + 1, z), (x + 1, y + 1, z + 1), (x, y + 1, z + 1)], c)
        if right: poly([(x + 1, y, z), (x + 1, y + 1, z), (x + 1, y + 1, z + 1), (x + 1, y, z + 1)], tuple(int(v * 0.8) for v in c))
        if left: poly([(x, y, z + 1), (x + 1, y, z + 1), (x + 1, y + 1, z + 1), (x, y + 1, z + 1)], tuple(int(v * 0.62) for v in c))
    return img, len(grid)

def main(out, per=30):
    out = pathlib.Path(out); out.mkdir(parents=True, exist_ok=True)
    rows = [r.split('\t') for r in open(ROOT / 'renderer/templates/mod-index.tsv').read().splitlines() if r.strip()]
    rows.sort(key=lambda r: (r[3], r[6], r[2]))
    font = ImageFont.load_default()
    cols, cw, chh = 6, 200, 236
    index = []
    for si in range(0, len(rows), per):
        part = rows[si:si + per]
        sheet = Image.new('RGB', (cols * cw, ((len(part) + cols - 1) // cols) * chh), (20, 20, 24)); dr = ImageDraw.Draw(sheet)
        for i, r in enumerate(part):
            num = si + i + 1
            try: im, n = render(SCHEM / r[1])
            except Exception as e: im, n = Image.new('RGB', (200, 200), (90, 0, 0)), 0
            x0, y0 = (i % cols) * cw, (i // cols) * chh
            sheet.paste(im, (x0, y0))
            dr.text((x0 + 3, y0 + 202), f'{num}. {r[2][:30]}', fill=(240, 240, 240), font=font)
            dr.text((x0 + 3, y0 + 216), f'{r[3][:16]} | {r[6][:14]} | {r[4]}', fill=(160, 160, 170), font=font)
            index.append(f'{num}\t{r[0]}\t{r[2]}\t{r[3]}\t{r[6]}\t{r[4]}')
        sheet.save(out / f'sheet_{si // per + 1:02d}.jpg', quality=82)
        print('sheet', si // per + 1, flush=True)
    (out / 'index.tsv').write_text('\n'.join(index) + '\n')

main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 30)
