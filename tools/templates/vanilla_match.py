#!/usr/bin/env python3
"""
Finds templates that are copies or reskins of Minecraft's own structures (village houses, temples, outposts...).
Compares each renderer/templates/schem/*.nbt with every data/minecraft/structure/**.nbt in the game jar, in all 4
turns and mirrored: same shape (where blocks are) and same block kinds once wood / stone / color types are ignored.
python3 tools/templates/vanilla_match.py client.jar > vanilla.tsv
"""
import sys, io, re, zipfile, pathlib, collections, nbtlib, gzip

ROOT = pathlib.Path(__file__).resolve().parents[2]
SCHEM = pathlib.Path(sys.argv[2]) if len(sys.argv) > 2 else ROOT / 'renderer/templates/schem'
SKIP = {'air', 'cave_air', 'void_air', 'structure_void', 'jigsaw'}
WOODS = 'oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|crimson|warped|pale_oak'
COLORS = 'white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black'
STONES = 'stone|cobblestone|mossy_cobblestone|stone_brick|mossy_stone_brick|cracked_stone_brick|andesite|polished_andesite|diorite|polished_diorite|granite|polished_granite|sandstone|smooth_sandstone|cut_sandstone|red_sandstone|smooth_red_sandstone|cut_red_sandstone|deepslate|cobbled_deepslate|deepslate_brick|deepslate_tile|polished_deepslate|blackstone|polished_blackstone|polished_blackstone_brick|brick|mud_brick|terracotta|end_stone_brick|prismarine|prismarine_brick|dark_prismarine|nether_brick|red_nether_brick|tuff|tuff_brick|polished_tuff|quartz|smooth_quartz'

def kind(name):
    """Block name with its material taken out: oak_stairs and spruce_stairs are both 'stairs'."""
    n = name.split(':')[-1]
    n = re.sub(rf'^(stripped_)?({WOODS})_', '', n)
    n = re.sub(rf'^({COLORS})_', '', n)
    n = re.sub(rf'^({STONES})s?(_|$)', r'stone\2', n)
    if n in ('log', 'wood', 'stem', 'hyphae', 'planks'): return 'wood'
    return n

def read(data):
    if data[:2] == b'\x1f\x8b': data = gzip.decompress(data)
    t = nbtlib.File.parse(io.BytesIO(data))
    pal = t['palette'] if 'palette' in t else t['palettes'][0]
    names = [str(b.get('Name', b.get('id'))).split(':')[-1] for b in pal]
    size = tuple(int(v) for v in t['size'])
    out = {}
    for b in t['blocks']:
        n = names[int(b['state'])]
        if n in SKIP: continue
        out[tuple(int(v) for v in b['pos'])] = kind(n)
    return size, out

def turns(size, blocks):
    """The build in its 4 turns, each also mirrored: (size, blocks) moved so the corner is at 0."""
    w, h, d = size
    for m in (False, True):
        for r in range(4):
            out = {}
            for (x, y, z), k in blocks.items():
                if m: x = w - 1 - x
                for _ in range(r): x, z = (d if _ % 2 == 0 else w) - 1 - z, x
                out[(x, y, z)] = k
            xs = min(p[0] for p in out); zs = min(p[2] for p in out)
            yield {(x - xs, y, z - zs): k for (x, y, z), k in out.items()}

def score(a, b):
    """0..1: how much two builds match - the same spots filled with the same kind of block."""
    same = sum(1 for p, k in a.items() if b.get(p) == k)
    return same / max(len(a), len(b))

def main(jar):
    vanilla = []
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if n.startswith('data/minecraft/structure/') and n.endswith('.nbt'):
                try:
                    size, bl = read(z.read(n))
                    if len(bl) >= 20: vanilla.append((n[len('data/minecraft/structure/'):-4], size, bl))
                except Exception as e:
                    bad = locals().get('bad', 0) + 1
                    if bad <= 3: print('# cannot read', n, repr(e)[:300], z.read(n)[:8], file=sys.stderr)
    print(f'# {len(vanilla)} vanilla structures', file=sys.stderr)
    if not vanilla:
        with zipfile.ZipFile(jar) as z:
            names = z.namelist()
            print(f'# jar has {len(names)} files; with "structure":', file=sys.stderr)
            for n in [n for n in names if 'structure' in n][:40]: print('#  ', n, file=sys.stderr)
            print('# .nbt files:', [n for n in names if n.endswith('.nbt')][:20], file=sys.stderr)
            print('# jars inside:', [n for n in names if n.endswith('.jar')][:20], file=sys.stderr)
    byfoot = collections.defaultdict(list)
    for v in vanilla: byfoot[tuple(sorted((v[1][0], v[1][2])))].append(v)
    print('file\tbest\tscore\tblocks')
    for p in sorted(SCHEM.glob('*.nbt')):
        try: size, bl = read(p.read_bytes())
        except Exception: continue
        if not bl: continue
        foot = tuple(sorted((size[0], size[2])))
        best, bs = '', 0.0
        # same footprint (+-2 for an extra porch / trimmed edge) and similar height
        cands = [v for f, vs in byfoot.items() if abs(f[0] - foot[0]) <= 2 and abs(f[1] - foot[1]) <= 2 for v in vs if abs(v[1][1] - size[1]) <= 3]
        if not cands: print(f'{p.name}\t\t0\t{len(bl)}'); continue
        vs = list(turns(size, bl))
        for name, vsize, vb in cands:
            if not (0.6 <= len(vb) / len(bl) <= 1.6): continue
            for t in vs:
                for dx in (-1, 0, 1):
                    for dz in (-1, 0, 1):
                        s = score({(x + dx, y, z + dz): k for (x, y, z), k in t.items()} if dx or dz else t, vb)
                        if s > bs: best, bs = name, s
        print(f'{p.name}\t{best}\t{bs:.2f}\t{len(bl)}', flush=True)

main(sys.argv[1])
