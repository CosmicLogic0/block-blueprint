#!/usr/bin/env python3
"""
Template audit: reads every renderer/templates/schem/*.nbt (structure files) and writes one line of facts per build,
so weak ones can be found: tiny or flat bits, unfinished jigsaw pieces of a bigger structure, near-empty shells,
builds made of one block, and exact or near copies of each other.
python3 tools/templates/audit.py > audit.tsv
"""
import sys, gzip, pathlib, collections, hashlib, nbtlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCHEM = ROOT / 'renderer/templates/schem'
SKIP = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:structure_void'}

def load(p):
    t = nbtlib.load(p)
    pal = [str(b.get('Name', b.get('id'))) for b in t['palette']] if 'palette' in t else [str(b.get('Name', b.get('id'))) for b in t['palettes'][0]]
    size = [int(v) for v in t['size']]
    cnt = collections.Counter(); jig = 0; ys = collections.Counter(); pos = []
    for b in t['blocks']:
        n = pal[int(b['state'])]
        if n == 'minecraft:jigsaw': jig += 1; continue
        if n in SKIP: continue
        cnt[n] += 1
        x, y, z = (int(v) for v in b['pos']); ys[y] += 1; pos.append((x, y, z, n))
    return size, cnt, jig, ys, pos

def main():
    print('\t'.join(['file', 'w', 'h', 'd', 'blocks', 'kinds', 'top_share', 'jigsaw', 'fill', 'layers_used', 'shape_hash', 'top3']))
    for p in sorted(SCHEM.glob('*.nbt')):
        try: size, cnt, jig, ys, pos = load(p)
        except Exception as e: print(p.name, 'ERROR', e, sep='\t'); continue
        n = sum(cnt.values()); w, h, d = size
        top = cnt.most_common(1)[0][1] / n if n else 1
        # the same shape and blocks regardless of where it sits: for finding copies
        hsh = hashlib.md5(repr(sorted(pos)).encode()).hexdigest()[:10]
        top3 = ','.join(f'{k.split(":")[-1]}:{v}' for k, v in cnt.most_common(3))
        print('\t'.join(str(v) for v in [p.name, w, h, d, n, len(cnt), f'{top:.2f}', jig, f'{n / max(1, w * h * d):.3f}', len(ys), hsh, top3]))

main()
