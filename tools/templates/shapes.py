#!/usr/bin/env python3
"""Groups templates that are the same shape (blocks in the same spots, any turn or mirror) - recolors of one build."""
import sys, pathlib, hashlib, collections, nbtlib
ROOT = pathlib.Path(__file__).resolve().parents[2]
SKIP = {'air', 'cave_air', 'void_air', 'structure_void', 'jigsaw'}
def shape(p):
    t = nbtlib.load(p); pal = t['palette'] if 'palette' in t else t['palettes'][0]
    names = [str(b.get('Name', b.get('id'))).split(':')[-1] for b in pal]
    pts = [tuple(int(v) for v in b['pos']) for b in t['blocks'] if names[int(b['state'])] not in SKIP]
    if not pts: return None, 0
    keys = []
    for m in (1, -1):
        for r in range(4):
            q = []
            for x, y, z in pts:
                x *= m
                for _ in range(r): x, z = -z, x
                q.append((x, y, z))
            mx = min(a[0] for a in q); my = min(a[1] for a in q); mz = min(a[2] for a in q)
            keys.append(hashlib.md5(repr(sorted((a - mx, b - my, c - mz) for a, b, c in q)).encode()).hexdigest()[:12])
    return min(keys), len(pts)
rows = [r.split('\t') for r in open(ROOT / 'renderer/templates/mod-index.tsv').read().splitlines() if r.strip()]
g = collections.defaultdict(list)
for r in rows:
    try: k, n = shape(ROOT / 'renderer/templates/schem' / r[1])
    except Exception: continue
    if k: g[k].append(r[0])
for k, ids in g.items():
    if len(ids) > 1: print('\t'.join(ids))
