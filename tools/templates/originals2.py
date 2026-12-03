#!/usr/bin/env python3
"""More of Build Blueprint's own free builds: the Christmas pack and new everyday builds.
usage: originals2.py <out dir for .nbt files> <tsv lines out>
Same rules as originals.py: only blocks that exist in Minecraft 1.14, so every build loads on every version."""
import math, sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from originals import B, door, bed, BY

FENCE = '{w}_fence[east=false,north=false,south=false,waterlogged=false,west=false]'
LANTERN = 'lantern[hanging=false]'
HLANTERN = 'lantern[hanging=true]'


def fence(w): return FENCE.format(w=w)


def stairs(m, facing, half='bottom'): return f'{m}_stairs[facing={facing},half={half},shape=straight,waterlogged=false]'


def slab(m, t='bottom'): return f'{m}_slab[type={t},waterlogged=false]'


def sphere(b, cx, cy, cz, r, s, ry=None, hollow=False):
    ry = ry or r
    for x in range(-int(r) - 1, int(r) + 2):
        for y in range(-int(ry) - 1, int(ry) + 2):
            for z in range(-int(r) - 1, int(r) + 2):
                d = (x / r) ** 2 + (y / ry) ** 2 + (z / r) ** 2
                if d <= 1 and (not hollow or d > (1 - 2.2 / r) ** 2): b.set(cx + x, cy + y, cz + z, s)


def disc(b, cx, y, cz, r, s):
    for x in range(-int(r) - 1, int(r) + 2):
        for z in range(-int(r) - 1, int(r) + 2):
            if x * x + z * z <= r * r + 0.5: b.set(cx + x, y, cz + z, s)


def ring(b, cx, y, cz, r, s):
    for x in range(-int(r) - 1, int(r) + 2):
        for z in range(-int(r) - 1, int(r) + 2):
            d = math.sqrt(x * x + z * z)
            if r - 0.5 <= d < r + 0.5: b.set(cx + x, y, cz + z, s)


def snow_on_top(b, chance_every=1):
    """A snow layer on every top surface (roofs, ground) - makes any build look wintery."""
    tops = {}
    for (x, y, z), s in b.g.items():
        if 'fence' in s or 'lantern' in s or 'torch' in s or 'pane' in s or 'door' in s or 'glass' in s or 'leaves' in s: continue
        if tops.get((x, z), -999) < y: tops[(x, z)] = y
    for (x, z), y in tops.items():
        if (x * 7 + z * 13) % chance_every == 0 and b.get(x, y + 1, z) is None: b.set(x, y + 1, z, 'snow[layers=1]')


# ================================================================ Christmas pack

def christmas_tree():
    b = B('Giant Christmas Tree', 'Christmas', 'A 30-block spruce Christmas tree with colored ornaments, glowing lights, a gold star and presents underneath.')
    H = 28
    for y in range(0, 4): b.set(0, y, 0, 'spruce_log[axis=y]')
    for y in range(3, H):
        t = (y - 3) / (H - 3)
        r = 9 * (1 - t) + 0.6
        if (y % 4) == 3: r += 0.8                      # the tiers stick out a little
        disc(b, 0, y, 0, r, 'spruce_leaves[distance=1,persistent=true]')
        b.set(0, y, 0, 'spruce_log[axis=y]')
    # ornaments and lights on the outside
    cols = ['red_wool', 'yellow_wool', 'light_blue_wool', 'magenta_wool', 'white_wool', 'glowstone', 'sea_lantern']
    i = 0
    for (x, y, z), s in list(b.g.items()):
        if 'leaves' not in s: continue
        out = sum(1 for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) if (x + dx, y, z + dz) not in b.g)
        if out and (x * 31 + y * 17 + z * 7) % 9 == 0:
            b.set(x, y, z, cols[i % len(cols)]); i += 1
    # star
    for dy, w in ((0, 1), (1, 2), (2, 1), (3, 0)):
        for dx in range(-w, w + 1): b.set(dx, H + dy, 0, 'gold_block')
    b.set(0, H + 1, 1, 'gold_block'); b.set(0, H + 1, -1, 'gold_block')
    b.set(0, H + 4, 0, 'glowstone')
    # presents
    for (x, z, c, r) in ((4, 9, 'red_wool', 'yellow_wool'), (-5, 8, 'blue_wool', 'white_wool'), (8, -3, 'lime_wool', 'red_wool'),
                         (-8, 2, 'purple_wool', 'yellow_wool'), (1, -9, 'white_wool', 'red_wool')):
        b.box(x, 0, z, x + 1, 1, z + 1, c)
        b.set(x, 2, z, r)
    return b


def gingerbread_house():
    b = B('Gingerbread House', 'Christmas', 'A gingerbread house with white icing on the roof edges, candy cane posts, gumdrops and a cookie path.')
    W, D = 10, 8
    b.box(0, 0, 0, W, 0, D, 'brown_terracotta')
    b.walls(0, 1, 0, W, 4, D, 'brown_terracotta')
    b.box(1, 1, 1, W - 1, 4, D - 1, 'air')
    b.box(1, 0, 1, W - 1, 0, D - 1, 'red_wool')
    for x in range(0, W + 1, 2):                         # icing band under the roof
        b.set(x, 4, 0, 'white_terracotta'); b.set(x, 4, D, 'white_terracotta')
    for z in range(0, D + 1, 2):
        b.set(0, 4, z, 'white_terracotta'); b.set(W, 4, z, 'white_terracotta')
    door(b, W // 2, 1, 0, 'spruce', 'south')
    for x in (2, 8):
        b.set(x, 2, 0, 'white_stained_glass_pane'); b.set(x, 3, 0, 'white_stained_glass_pane')
        b.set(x - 1, 2, 0, 'pink_terracotta'); b.set(x + 1, 2, 0, 'pink_terracotta')
    for z in (3, 5): b.set(0, 2, z, 'white_stained_glass_pane'); b.set(W, 2, z, 'white_stained_glass_pane')
    top = b.gable(0, W, 0, D, 5, 'dark_oak_stairs', 'brown_terracotta')
    # white icing drips on the roof edges
    for x in range(-1, W + 2):
        b.set(x, 4, -1, 'white_wool' if x % 2 == 0 else None); b.set(x, 4, D + 1, 'white_wool' if x % 2 == 0 else None)
    # gumdrops on the ridge
    gum = ['red_wool', 'lime_wool', 'yellow_wool', 'magenta_wool', 'orange_wool', 'light_blue_wool']
    for i, x in enumerate(range(0, W + 1, 2)): b.set(x, top, D // 2, gum[i % len(gum)])
    # candy cane posts by the door
    for x in (W // 2 - 2, W // 2 + 2):
        for y in range(1, 5): b.set(x, y, -2, 'red_wool' if y % 2 else 'white_wool')
        b.set(x, 5, -2, 'white_wool'); b.set(x + (1 if x > W // 2 else -1), 5, -2, 'red_wool')
        b.set(x, 0, -2, 'white_wool')
    # cookie path
    for z in range(-6, 0): b.set(W // 2, 0, z, 'smooth_sandstone' if z % 2 else 'sandstone')
    b.set(W // 2, 0, -1, 'smooth_sandstone')
    # inside: table with cookies, fireplace
    b.set(2, 1, 6, 'crafting_table'); b.set(3, 1, 6, 'furnace[facing=south,lit=true]')
    b.set(8, 1, 6, 'campfire[facing=south,lit=true,signal_fire=false,waterlogged=false]')
    b.set(5, 3, 4, HLANTERN)
    return b


def santas_workshop():
    b = B("Santa's Workshop", 'Christmas', 'A snowy two-story workshop: red and white walls, a big chimney, a present sorting room, toy shelves and lanterns.')
    W, D = 14, 10
    b.box(0, 0, 0, W, 0, D, 'stone_bricks')
    b.walls(0, 1, 0, W, 6, D, 'red_terracotta')
    b.frame(0, 1, 0, W, 6, D, 'spruce_log[axis=y]')
    for x in (4, 10):
        for y in range(1, 7): b.set(x, y, 0, 'spruce_log[axis=y]'); b.set(x, y, D, 'spruce_log[axis=y]')
    for y in (3, 6):
        for x in range(0, W + 1): b.set(x, y + 1 if y == 6 else y, 0, 'white_terracotta') if y == 3 else None
    for x in range(0, W + 1):
        b.set(x, 7, 0, 'spruce_log[axis=x]'); b.set(x, 7, D, 'spruce_log[axis=x]')
    for z in range(0, D + 1):
        b.set(0, 7, z, 'spruce_log[axis=z]'); b.set(W, 7, z, 'spruce_log[axis=z]')
    b.box(1, 1, 1, W - 1, 7, D - 1, 'air')
    b.box(1, 4, 1, W - 1, 4, D - 1, 'spruce_planks')     # upper floor
    b.box(1, 0, 1, W - 1, 0, D - 1, 'spruce_planks')
    door(b, 7, 1, 0, 'spruce', 'south'); b.set(6, 1, 0, 'red_terracotta'); b.set(8, 1, 0, 'red_terracotta')
    for x in (2, 12):
        for y in (2, 5): b.set(x, y, 0, 'glass_pane'); b.set(x, y, D, 'glass_pane')
    for z in (3, 7):
        for y in (2, 5): b.set(0, y, z, 'glass_pane'); b.set(W, y, z, 'glass_pane')
    top = b.gable(0, W, 0, D, 8, 'spruce_stairs', 'white_terracotta')
    # chimney
    b.box(11, 1, 7, 12, top + 1, 8, 'bricks')
    b.set(11, top + 2, 7, 'campfire[facing=north,lit=true,signal_fire=true,waterlogged=false]')
    # downstairs: toy benches and presents
    for x in range(2, 6): b.set(x, 1, 8, 'crafting_table' if x % 2 else 'barrel[facing=up,open=false]')
    for (x, z, c) in ((8, 7, 'red_wool'), (9, 7, 'lime_wool'), (8, 8, 'blue_wool'), (10, 8, 'yellow_wool'), (9, 8, 'white_wool')): b.set(x, 1, z, c)
    b.set(9, 2, 8, 'red_wool')
    # stairs up
    for i in range(3): b.set(12 - i, 1 + i, 2, stairs('spruce', 'west'))
    b.box(10, 4, 1, 12, 4, 3, 'air')
    # upstairs: Santa's office
    bed(b, 2, 5, 7, 'red', 'south'); b.set(2, 5, 6, None); bed(b, 2, 5, 7, 'red', 'south')
    b.set(5, 5, 8, 'bookshelf'); b.set(6, 5, 8, 'bookshelf'); b.set(4, 5, 8, 'chest[facing=north,type=single,waterlogged=false]')
    for x in (3, 7, 11): b.set(x, 3, 5, HLANTERN); b.set(x, 7, 5, HLANTERN)
    # front: lanterns and a wreath
    b.set(7, 4, -1, 'oak_leaves[distance=1,persistent=true]'); b.set(7, 4, -1, 'spruce_leaves[distance=1,persistent=true]')
    for x in (5, 9): b.set(x, 1, -2, fence('spruce')); b.set(x, 2, -2, LANTERN)
    snow_on_top(b)
    return b


def snowman():
    b = B('Snowman', 'Christmas', 'A tall snowman with a top hat, scarf, coal buttons and stick arms.')
    sphere(b, 0, 4, 0, 4.6, 'snow_block')
    sphere(b, 0, 11, 0, 3.4, 'snow_block')
    sphere(b, 0, 16, 0, 2.6, 'snow_block')
    for y in (9, 11, 13): b.set(0, y, -3 if y != 11 else -4, 'coal_block')
    b.set(-1, 17, -3, 'coal_block'); b.set(1, 17, -3, 'coal_block')     # eyes
    b.set(0, 16, -3, 'orange_wool'); b.set(0, 16, -4, 'orange_wool')     # carrot nose
    for x in (-1, 0, 1): b.set(x, 15, -3, 'black_wool') if x != 0 else None
    for x in range(-3, 4):                                               # scarf
        for z in range(-3, 4):
            if 2.2 <= math.sqrt(x * x + z * z) <= 3.3: b.set(x, 14, z, 'red_wool')
    for y in (12, 13): b.set(2, y, -3, 'red_wool')
    disc(b, 0, 19, 0, 2.6, 'black_wool')                                 # hat
    for y in range(20, 23): disc(b, 0, y, 0, 1.6, 'black_wool')
    disc(b, 0, 20, 0, 1.6, 'red_wool')
    for i in range(1, 6):                                                # arms
        b.set(3 + i, 11 + i // 2, 0, 'spruce_fence[east=true,north=false,south=false,waterlogged=false,west=true]')
        b.set(-3 - i, 11 + i // 2, 0, 'spruce_fence[east=true,north=false,south=false,waterlogged=false,west=true]')
    return b


def giant_present():
    b = B('Giant Present', 'Christmas', 'A house-sized present with a ribbon and a bow - hollow, so it can be a secret room.')
    S = 10
    b.box(0, 0, 0, S, S, S, 'red_concrete')
    b.box(1, 1, 1, S - 1, S - 1, S - 1, 'air')
    for i in range(0, S + 1):
        for j in (S // 2 - 1, S // 2, S // 2 + 1):
            b.set(j, i, 0, 'yellow_concrete'); b.set(j, i, S, 'yellow_concrete')
            b.set(0, i, j, 'yellow_concrete'); b.set(S, i, j, 'yellow_concrete')
            b.set(j, S, i, 'yellow_concrete'); b.set(i, S, j, 'yellow_concrete')
    m = S // 2
    for dx, dy in ((0, 1), (-1, 1), (1, 1), (-2, 2), (-3, 2), (-3, 3), (-2, 3), (2, 2), (3, 2), (3, 3), (2, 3), (0, 2)):
        b.set(m + dx, S + dy, m, 'yellow_concrete'); b.set(m, S + dy, m + dx, 'yellow_concrete')
    door(b, m, 1, 0, 'spruce', 'south')
    b.set(m, 5, m, HLANTERN)
    return b


def reindeer_stable():
    b = B('Reindeer Stable', 'Christmas', 'An open spruce stable with four stalls, hay, water troughs and a hayloft.')
    W, D = 16, 8
    b.box(0, 0, 0, W, 0, D, 'spruce_planks')
    for x in range(0, W + 1, 4):
        for y in range(1, 5): b.set(x, y, 0, 'spruce_log[axis=y]'); b.set(x, y, D, 'spruce_log[axis=y]')
    b.walls(0, 1, D, W, 4, D, 'spruce_planks')
    for x in range(0, W + 1, 4): b.set(x, 1, D, 'spruce_log[axis=y]')
    b.box(0, 1, 0, 0, 4, D, 'spruce_planks'); b.box(W, 1, 0, W, 4, D, 'spruce_planks')
    for x in range(4, W, 4):                             # stall dividers
        for z in range(3, D): b.set(x, 1, z, fence('spruce')); b.set(x, 2, z, fence('spruce'))
    for x0 in range(0, W, 4):
        b.set(x0 + 2, 1, D - 1, 'hay_block[axis=y]')
        b.set(x0 + 1, 1, D - 1, 'cauldron[level=3]')
        for x in range(x0 + 1, x0 + 4): b.set(x, 1, 0, 'spruce_fence_gate[facing=south,in_wall=false,open=false,powered=false]' if x == x0 + 2 else fence('spruce'))
    b.box(0, 5, 0, W, 5, D, 'spruce_planks')             # hayloft floor
    for x in range(1, W, 3): b.set(x, 6, D - 2, 'hay_block[axis=x]'); b.set(x + 1, 6, D - 2, 'hay_block[axis=x]')
    b.gable(0, W, 0, D, 6, 'dark_oak_stairs', 'spruce_planks')
    for x in range(2, W, 4): b.set(x, 4, 1, HLANTERN)
    snow_on_top(b)
    return b


def market_stall():
    b = B('Christmas Market Stall', 'Christmas', 'A wooden market stall with a red and white striped roof, lanterns, a counter and goods on display.')
    W, D = 6, 4
    b.box(0, 0, 0, W, 0, D, 'spruce_planks')
    for x, z in ((0, 0), (W, 0), (0, D), (W, D)):
        for y in range(1, 4): b.set(x, y, z, 'spruce_log[axis=y]')
    b.walls(0, 1, D, W, 3, D, 'spruce_planks'); b.box(0, 1, 1, 0, 3, D, 'spruce_planks'); b.box(W, 1, 1, W, 3, D, 'spruce_planks')
    for x in range(1, W): b.set(x, 1, 1, 'spruce_planks'); b.set(x, 2, 1, slab('spruce', 'bottom'))
    for z in range(-1, D + 2):                            # striped sloped roof
        y = 5 if z <= D // 2 else 5
        for x in range(-1, W + 2):
            c = 'red_wool' if x % 2 == 0 else 'white_wool'
            b.set(x, 4 + (1 if 0 <= z <= D else 0), z, c)
    for x in range(-1, W + 2): b.set(x, 4, -1, 'red_wool' if x % 2 == 0 else 'white_wool')
    for x in (1, 3, 5): b.set(x, 3, 1, HLANTERN)
    for x, s in ((1, 'cake[bites=0]'), (2, 'pumpkin'), (4, 'melon'), (5, 'hay_block[axis=y]')): b.set(x, 2, 1, s) if 'cake' in s else b.set(x, 2, 2, s)
    b.set(3, 1, 3, 'barrel[facing=up,open=false]'); b.set(2, 1, 3, 'chest[facing=north,type=single,waterlogged=false]')
    b.set(-1, 1, -1, fence('spruce')); b.set(-1, 2, -1, LANTERN)
    return b


def sleigh():
    b = B("Santa's Sleigh", 'Christmas', 'A red sleigh with gold runners, a seat and a sack of presents.')
    L = 11
    for x in range(0, L + 1):                             # runners
        b.set(x, 0, 0, 'gold_block'); b.set(x, 0, 4, 'gold_block')
    for z in (0, 4):
        b.set(L + 1, 1, z, 'gold_block'); b.set(L + 2, 2, z, 'gold_block'); b.set(L + 2, 3, z, 'gold_block'); b.set(L + 1, 4, z, 'gold_block')
    for x in (2, 6, 9):
        b.set(x, 1, 0, 'gold_block'); b.set(x, 1, 4, 'gold_block')
    b.box(0, 2, 0, L, 2, 4, 'red_concrete')
    b.walls(0, 3, 0, L, 4, 4, 'red_concrete')
    b.box(1, 3, 1, L - 1, 4, 3, 'air')
    for x in range(0, L + 1): b.set(x, 5, 0, 'gold_block') if x % 3 == 0 else None
    b.box(L - 1, 5, 0, L, 6, 4, 'red_concrete'); b.box(L - 1, 5, 1, L - 1, 6, 3, 'air')
    for z in (1, 2, 3): b.set(6, 3, z, stairs('red_nether_brick', 'east'))
    sphere(b, 2, 5, 2, 2.2, 'brown_wool')
    for x, y, z, c in ((1, 7, 2, 'red_wool'), (3, 7, 1, 'lime_wool'), (2, 8, 2, 'yellow_wool'), (3, 6, 3, 'light_blue_wool')): b.set(x, y, z, c)
    return b


def candy_cane_arch():
    b = B('Candy Cane Arch', 'Christmas', 'A tall archway of two striped candy canes over a path - a festive entrance for a town or base.')
    H, R = 12, 4
    for side, x0 in ((-1, -R - 1), (1, R + 1)):
        for y in range(0, H):
            c = 'red_concrete' if (y // 2) % 2 == 0 else 'white_concrete'
            for dx in (0, 1): b.set(x0 + dx * side, y, 0, c); b.set(x0 + dx * side, y, 1, c)
    for i in range(0, 13):                               # the hooks curve inward over the path
        a = math.pi * i / 12
        x = round(R * math.cos(a)); y = H + round(R * math.sin(a) * 0.8)
        c = 'red_concrete' if i % 3 else 'white_concrete'
        for dz in (0, 1): b.set(x, y, dz, c); b.set(x + (1 if x >= 0 else -1), y, dz, c)
    for x in range(-R, R + 1):
        for z in range(-3, 5): b.set(x, -1, z, 'snow_block' if abs(x) >= R - 1 else 'gravel')
    return b


def ice_rink():
    b = B('Ice Skating Rink', 'Christmas', 'An oval ice rink with a fence, lantern posts, benches and a small Christmas tree in the middle.')
    A, C = 13, 8
    for x in range(-A - 2, A + 3):
        for z in range(-C - 2, C + 3):
            d = (x / A) ** 2 + (z / C) ** 2
            if d <= 1: b.set(x, 0, z, 'packed_ice')
            elif d <= 1.35: b.set(x, 0, z, 'spruce_planks' if d <= 1.2 else 'snow_block')
            if 1.0 < d <= 1.15: b.set(x, 1, z, fence('spruce'))
    for i in range(10):
        a = 2 * math.pi * i / 10
        x, z = round((A + 2) * math.cos(a)), round((C + 2) * math.sin(a))
        for y in range(1, 4): b.set(x, y, z, fence('dark_oak'))
        b.set(x, 4, z, LANTERN)
    b.set(-3, 1, 0, None)
    for x in (-A - 1, A + 1):                            # benches at the ends
        for z in (-1, 0, 1): b.set(x, 1, z, stairs('spruce', 'east' if x < 0 else 'west'))
    for x in (-A, A): b.set(x, 1, 0, None)                # gaps in the fence to get in
    for y in range(1, 3): b.set(0, y, 0, 'spruce_log[axis=y]')
    for y, r in ((2, 2), (3, 1.5), (4, 1), (5, 0.5)): disc(b, 0, y, 0, r, 'spruce_leaves[distance=1,persistent=true]')
    b.set(0, 6, 0, 'gold_block'); b.set(1, 3, 0, 'red_wool'); b.set(-1, 3, 1, 'yellow_wool')
    return b


# ================================================================ new everyday builds

def tavern():
    b = B('Village Tavern', 'Medieval', 'A two-story timber-frame tavern: bar counter, tables, fireplace, rooms upstairs and a hanging sign post.')
    W, D = 14, 10
    b.box(0, 0, 0, W, 0, D, 'cobblestone')
    b.walls(0, 1, 0, W, 1, D, 'cobblestone')
    b.walls(0, 2, 0, W, 4, D, 'white_terracotta')
    b.walls(-1, 5, -1, W + 1, 8, D + 1, 'white_terracotta')
    b.frame(0, 1, 0, W, 4, D, 'dark_oak_log[axis=y]'); b.frame(-1, 5, -1, W + 1, 8, D + 1, 'dark_oak_log[axis=y]')
    for x in range(-1, W + 2): b.set(x, 5, -1, 'dark_oak_log[axis=x]'); b.set(x, 5, D + 1, 'dark_oak_log[axis=x]')
    for z in range(-1, D + 2): b.set(-1, 5, z, 'dark_oak_log[axis=z]'); b.set(W + 1, 5, z, 'dark_oak_log[axis=z]')
    for x in (4, 10):
        for y in range(2, 5): b.set(x, y, 0, 'dark_oak_log[axis=y]'); b.set(x, y, D, 'dark_oak_log[axis=y]')
        for y in range(6, 9): b.set(x, y, -1, 'dark_oak_log[axis=y]'); b.set(x, y, D + 1, 'dark_oak_log[axis=y]')
    b.box(1, 1, 1, W - 1, 4, D - 1, 'air'); b.box(0, 6, 0, W, 8, D, 'air')
    b.box(0, 5, 0, W, 5, D, 'spruce_planks')
    b.box(1, 0, 1, W - 1, 0, D - 1, 'spruce_planks')
    door(b, 7, 1, 0, 'dark_oak', 'south'); b.set(7, 1, 0, None); door(b, 7, 1, 0, 'dark_oak', 'south')
    for x in (2, 12):
        b.set(x, 2, 0, 'glass_pane'); b.set(x, 3, 0, 'glass_pane'); b.set(x, 2, D, 'glass_pane'); b.set(x, 3, D, 'glass_pane')
        b.set(x, 7, -1, 'glass_pane'); b.set(x, 7, D + 1, 'glass_pane')
    for z in (3, 7): b.set(0, 2, z, 'glass_pane'); b.set(W, 2, z, 'glass_pane'); b.set(-1, 7, z, 'glass_pane'); b.set(W + 1, 7, z, 'glass_pane')
    b.gable(-1, W + 1, -1, D + 1, 9, 'dark_oak_stairs', 'white_terracotta')
    # bar
    for z in range(5, 9): b.set(10, 1, z, 'spruce_planks'); b.set(10, 2, z, slab('spruce'))
    for z in range(5, 9): b.set(13, 1, z, 'barrel[facing=west,open=false]'); b.set(13, 2, z, 'barrel[facing=west,open=false]')
    # tables
    for (x, z) in ((3, 3), (3, 7), (7, 5)):
        b.set(x, 1, z, fence('spruce')); b.set(x, 2, z, 'spruce_pressure_plate[powered=false]')
        b.set(x - 1, 1, z, stairs('spruce', 'east')); b.set(x + 1, 1, z, stairs('spruce', 'west'))
    # fireplace
    b.box(0, 1, 4, 0, 4, 6, 'bricks'); b.set(1, 1, 5, 'campfire[facing=east,lit=true,signal_fire=false,waterlogged=false]')
    b.box(-1, 1, 4, -1, 13, 6, 'bricks'); b.box(-2, 9, 4, -2, 14, 6, 'bricks')
    # stairs + rooms upstairs
    for i in range(4): b.set(1 + i, 1 + i, 9, stairs('spruce', 'east'))
    b.box(1, 5, 8, 5, 5, 9, 'air')
    for x0 in (3, 9): bed(b, x0, 6, 1, 'blue' if x0 == 3 else 'green', 'north')
    for z in range(0, D + 1): b.set(7, 6, z, 'spruce_planks'); b.set(7, 7, z, 'spruce_planks')
    b.set(7, 6, 5, None); b.set(7, 7, 5, None)
    for x in (3, 11): b.set(x, 4, 5, HLANTERN); b.set(x, 8, 5, HLANTERN)
    # sign post
    for y in range(1, 5): b.set(W + 2, y, -2, fence('dark_oak'))
    b.set(W + 2, 5, -2, 'dark_oak_planks'); b.set(W + 1, 5, -2, fence('dark_oak')); b.set(W + 1, 4, -2, HLANTERN)
    return b


def wizard_tower():
    b = B('Wizard Tower', 'Towers', 'A round stone tower with a purple pointed roof, a spiral stair, a library room and an observatory balcony.')
    R, H = 5, 22
    for y in range(0, H):
        ring(b, 0, y, 0, R, 'stone_bricks' if y % 7 else 'mossy_stone_bricks')
        if y == 0: disc(b, 0, 0, 0, R, 'stone_bricks')
    for y in (7, 14): disc(b, 0, y, 0, R - 1, 'spruce_planks')
    for y in range(1, H):                                 # spiral stair
        a = y * math.pi / 4
        x, z = round(2.5 * math.cos(a)), round(2.5 * math.sin(a))
        b.set(x, y, z, slab('stone_brick', 'bottom' if y % 2 else 'top'))
        if y in (7, 14): b.set(x, y, z, None); b.set(round(2.5 * math.cos(a + 0.6)), y, round(2.5 * math.sin(a + 0.6)), None)
    b.set(0, 1, -R, None); b.set(0, 2, -R, None)
    for y in (3, 10, 17):
        for (x, z) in ((R, 0), (-R, 0), (0, R), (0, -R)):
            if not (y < 3 and z == -R): b.set(x, y, z, 'purple_stained_glass_pane') if y != 3 or z != -R else None
    for y in range(8, 11):                                # library
        for a in range(0, 360, 30):
            x, z = round((R - 1) * math.cos(math.radians(a))), round((R - 1) * math.sin(math.radians(a)))
            if (x, z) not in ((R - 1, 0), (-(R - 1), 0), (0, R - 1), (0, -(R - 1))): b.set(x, y, z, 'bookshelf')
    b.set(0, 8, 0, 'enchanting_table'); b.set(0, 15, 0, 'brewing_stand[has_bottle_0=false,has_bottle_1=false,has_bottle_2=false]')
    ring(b, 0, H, 0, R + 1, 'stone_brick_slab[type=bottom,waterlogged=false]')    # balcony
    disc(b, 0, H - 1, 0, R + 1, 'stone_bricks'); disc(b, 0, H - 1, 0, R - 1, 'spruce_planks')
    for y in range(0, 12):                                # pointed roof
        r = (R + 1) * (1 - y / 12)
        ring(b, 0, H + 2 + y, 0, max(r, 0.4), 'purple_terracotta' if y % 3 else 'purple_concrete')
    for y in range(0, 3): b.set(0, H + 14 + y, 0, 'end_rod[facing=up]' if y == 2 else 'purple_concrete')
    ring(b, 0, H + 1, 0, R, 'stone_bricks')
    for (x, z) in ((R, 0), (-R, 0), (0, R), (0, -R)): b.set(x, H + 1, z, None)
    b.set(0, H + 1, 0, 'lantern[hanging=false]')
    door(b, 0, 1, -R, 'spruce', 'south')
    return b


def lighthouse():
    b = B('Lighthouse', 'Towers', 'A red and white striped lighthouse on a rocky base, with a keeper\'s cottage and a glowing lamp room.')
    R, H = 4, 24
    for x in range(-8, 9):                                # rocky base
        for z in range(-8, 9):
            d = math.sqrt(x * x + z * z) + ((x * 7 + z * 3) % 3) * 0.4
            if d <= 8: b.set(x, 0, z, 'stone' if (x + z) % 3 else 'andesite')
            if d <= 6: b.set(x, 1, z, 'stone' if (x * z) % 4 else 'cobblestone')
    for y in range(2, H):
        r = R - (y - 2) / (H - 2) * 1.2
        ring(b, 0, y, 0, r, 'red_concrete' if ((y - 2) // 4) % 2 == 0 else 'white_concrete')
    for y in (2, H - 1): disc(b, 0, y, 0, 2.8, 'smooth_stone')
    for y in range(3, H - 1): b.set(round(2 * math.cos(y)), y, round(2 * math.sin(y)), 'ladder[facing=north,waterlogged=false]') if False else None
    disc(b, 0, H, 0, 4, 'smooth_stone')
    ring(b, 0, H + 1, 0, 4, 'iron_bars[east=false,north=false,south=false,waterlogged=false,west=false]')
    for y in (H + 1, H + 2, H + 3):
        ring(b, 0, y, 0, 2.2, 'glass')
    b.box(-1, H + 1, -1, 1, H + 3, 1, 'sea_lantern'); b.box(0, H + 1, 0, 0, H + 3, 0, 'glowstone')
    disc(b, 0, H + 4, 0, 3, 'black_concrete'); disc(b, 0, H + 5, 0, 2, 'black_concrete'); b.set(0, H + 6, 0, 'black_concrete')
    b.set(0, H + 7, 0, 'lightning_rod') if False else b.set(0, H + 7, 0, 'iron_bars[east=false,north=false,south=false,waterlogged=false,west=false]')
    door(b, 0, 2, -4, 'spruce', 'south'); b.set(0, 1, -5, stairs('stone_brick', 'south'))
    # keeper's cottage
    b.box(4, 2, 2, 9, 2, 7, 'spruce_planks')
    b.walls(4, 3, 2, 9, 5, 7, 'white_terracotta'); b.box(5, 3, 3, 8, 5, 6, 'air')
    b.frame(4, 3, 2, 9, 5, 7, 'spruce_log[axis=y]')
    door(b, 7, 3, 2, 'spruce', 'south'); b.set(9, 4, 5, 'glass_pane'); b.set(5, 4, 2, 'glass_pane')
    b.gable(4, 9, 2, 7, 6, 'dark_oak_stairs', 'white_terracotta')
    bed(b, 8, 3, 5, 'blue', 'south'); b.set(5, 3, 6, 'crafting_table'); b.set(6, 3, 6, 'barrel[facing=up,open=false]')
    return b


def treehouse():
    b = B('Treehouse', 'Houses', 'A big oak tree with a two-room treehouse in its branches, a rope ladder, a deck and a lookout.')
    for y in range(0, 16):                               # trunk
        for x in (0, 1):
            for z in (0, 1): b.set(x, y, z, 'oak_log[axis=y]')
    for dx, dz in ((-1, 0), (2, 1), (0, -1), (1, 2)):    # roots
        b.set(dx, 0, dz, 'oak_log[axis=y]'); b.set(dx, 1, dz, 'oak_log[axis=y]') if dx in (-1, 2) else None
    for y in (16, 18): sphere(b, 0, y + 2, 0, 6.5 if y == 16 else 5, 'oak_leaves[distance=1,persistent=true]', ry=3.5)
    for x in range(-5, 7):                               # platform
        for z in range(-5, 7): b.set(x, 8, z, 'spruce_planks') if abs(x - 0.5) <= 5.5 and abs(z - 0.5) <= 5.5 else None
    for x in range(-5, 7):
        for z in range(-5, 7):
            if abs(x - 0.5) == 5.5 or abs(z - 0.5) == 5.5: b.set(x, 9, z, fence('spruce'))
    for y in range(9, 12):                               # cabin on one side
        for x in range(-4, 0):
            for z in range(-4, 2):
                if x in (-4, -1) or z in (-4, 1): b.set(x, y, z, 'oak_planks')
    b.box(-4, 9, -4, -4, 11, -4, 'spruce_log[axis=y]'); b.box(-1, 9, -4, -1, 11, -4, 'spruce_log[axis=y]')
    b.box(-4, 12, -4, -1, 12, 1, 'spruce_planks')
    b.set(-1, 9, -1, None); b.set(-1, 10, -1, None)
    b.set(-4, 10, -2, 'glass_pane'); b.set(-2, 10, -4, 'glass_pane')
    bed(b, -3, 9, -3, 'lime', 'south')
    for y in range(1, 9): b.set(2, y, 1, 'ladder[facing=east,waterlogged=false]')
    b.set(2, 8, 1, None)
    for x, z in ((4, 4), (4, -3)): b.set(x, 9, z, 'chest[facing=west,type=single,waterlogged=false]') if x == 4 and z == -3 else b.set(x, 9, z, LANTERN)
    for y in range(12, 15): b.set(3, y, 3, fence('spruce'))           # lookout pole and flag
    b.set(3, 15, 3, 'red_wool'); b.set(4, 15, 3, 'red_wool'); b.set(3, 14, 4, None)
    b.set(0, 0, -1, None)
    return b


def stone_bridge():
    b = B('Stone Arch Bridge', 'Decor', 'A three-arch stone bridge with railings and lamp posts, long enough to cross a river.')
    L, Wd = 30, 4
    for x in range(0, L + 1):
        for z in range(0, Wd + 1): b.set(x, 6, z, 'stone_bricks')
        b.set(x, 7, 0, 'stone_brick_wall[east=low,north=none,south=none,up=false,waterlogged=false,west=low]')
        b.set(x, 7, Wd, 'stone_brick_wall[east=low,north=none,south=none,up=false,waterlogged=false,west=low]')
    for cx in (5, 15, 25):                               # arches and piers
        for x in range(cx - 5, cx + 6):
            for y in range(0, 6):
                inside = (x - cx) ** 2 / 16 + (y + 0.5) ** 2 / 25 < 1
                if not inside:
                    for z in range(0, Wd + 1): b.set(x, y, z, 'stone_bricks' if (x + y) % 5 else 'mossy_stone_bricks')
    for x in (0, 10, 20, 30):
        for y in range(7, 10): b.set(x, y, 0, 'stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]'); b.set(x, y, Wd, 'stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]')
        b.set(x, 10, 0, LANTERN); b.set(x, 10, Wd, LANTERN)
    return b


def fountain():
    b = B('Town Fountain', 'Decor', 'A round three-tier town square fountain with flower beds and benches around it.')
    disc(b, 0, 0, 0, 9, 'stone_bricks')
    ring(b, 0, 1, 0, 6, 'stone_brick_slab[type=bottom,waterlogged=false]')
    ring(b, 0, 1, 0, 5, 'stone_bricks')
    disc(b, 0, 1, 0, 4.5, 'water[level=0]')
    for y in range(1, 7): b.set(0, y, 0, 'stone_bricks')
    disc(b, 0, 4, 0, 2.5, 'stone_bricks'); ring(b, 0, 5, 0, 2.5, 'stone_brick_slab[type=bottom,waterlogged=false]')
    disc(b, 0, 5, 0, 1.5, 'water[level=0]'); b.set(0, 5, 0, 'stone_bricks')
    disc(b, 0, 7, 0, 1, 'chiseled_stone_bricks'); b.set(0, 8, 0, 'water[level=0]')
    for i in range(8):
        a = 2 * math.pi * i / 8
        x, z = round(7.5 * math.cos(a)), round(7.5 * math.sin(a))
        b.set(x, 1, z, 'grass_block[snowy=false]' if i % 2 else 'spruce_planks')
        if i % 2: b.set(x, 2, z, ['poppy', 'dandelion', 'cornflower', 'allium'][i // 2])
        else: b.set(x, 1, z, stairs('spruce', ['west', 'north', 'east', 'south'][i // 2]))
    for (x, z) in ((9, 0), (-9, 0), (0, 9), (0, -9)):
        for y in range(1, 4): b.set(x, y, z, fence('dark_oak'))
        b.set(x, 4, z, LANTERN)
    return b


def barn_silo():
    b = B('Barn and Silo', 'Farms', 'A big red barn with a hayloft and animal stalls, plus a round silo next to it.')
    W, D = 14, 12
    b.box(0, 0, 0, W, 0, D, 'cobblestone')
    b.walls(0, 1, 0, W, 6, D, 'red_terracotta')
    b.frame(0, 1, 0, W, 6, D, 'white_terracotta')
    b.box(1, 1, 1, W - 1, 6, D - 1, 'air')
    for x in range(0, W + 1): b.set(x, 6, 0, 'white_terracotta'); b.set(x, 6, D, 'white_terracotta')
    b.box(5, 1, 0, 9, 4, 0, 'air')                        # big doors, opened
    for y in range(1, 5): b.set(5, y, 0, 'white_terracotta'); b.set(9, y, 0, 'white_terracotta')
    b.box(6, 1, 0, 8, 4, 0, 'air')
    for x in range(5, 10): b.set(x, 5, 0, 'white_terracotta')
    b.box(1, 5, 6, W - 1, 5, D - 1, 'spruce_planks')      # hayloft
    for x in range(1, W, 2): b.set(x, 6, D - 2, 'hay_block[axis=y]'); b.set(x + 1, 6, D - 1, 'hay_block[axis=y]')
    for z in range(1, 5):                                 # stalls
        b.set(4, 1, z, fence('spruce')); b.set(10, 1, z, fence('spruce'))
    b.gable(0, W, 0, D, 7, 'dark_oak_stairs', 'red_terracotta')
    b.set(7, 9, -1, 'white_terracotta'); b.set(7, 10, -1, 'white_terracotta')
    # silo
    for y in range(0, 16): ring(b, W + 5, y, 6, 3, 'white_terracotta' if y % 5 == 0 else 'light_gray_concrete')
    disc(b, W + 5, 0, 6, 2.5, 'cobblestone')
    for y in range(16, 19): ring(b, W + 5, y, 6, 3 - (y - 16), 'gray_concrete')
    b.set(W + 5, 19, 6, 'gray_concrete')
    for y in range(1, 15): b.set(W + 2, y, 6, 'ladder[facing=west,waterlogged=false]')
    return b


def modern_villa():
    b = B('Modern Villa', 'Modern & Fun', 'A two-story modern villa: white concrete, big glass walls, a flat roof terrace and a pool with a deck.')
    b.box(0, 0, 0, 20, 0, 12, 'smooth_stone')
    b.walls(0, 1, 0, 12, 4, 10, 'white_concrete'); b.box(1, 1, 1, 11, 4, 9, 'air')
    for x in range(1, 12): b.set(x, 2, 0, 'glass_pane'); b.set(x, 3, 0, 'glass_pane')
    b.box(0, 5, 0, 13, 5, 11, 'white_concrete')           # upper floor overhangs
    b.walls(4, 6, 3, 13, 9, 11, 'white_concrete'); b.box(5, 6, 4, 12, 9, 10, 'air')
    for x in range(5, 13): b.set(x, 7, 3, 'glass_pane'); b.set(x, 8, 3, 'glass_pane')
    for z in range(4, 11): b.set(13, 7, z, 'glass_pane'); b.set(13, 8, z, 'glass_pane')
    b.box(4, 10, 3, 13, 10, 11, 'white_concrete')
    for x in range(5, 13): b.set(x, 7, 11, 'glass_pane'); b.set(x, 8, 11, 'glass_pane')     # glass all round upstairs
    for z in range(4, 11): b.set(4, 7, z, 'glass_pane'); b.set(4, 8, z, 'glass_pane')
    for x in range(1, 12): b.set(x, 2, 10, 'glass_pane'); b.set(x, 3, 10, 'glass_pane')
    for z in range(1, 10): b.set(12, 2, z, 'glass_pane'); b.set(12, 3, z, 'glass_pane')
    for x in range(4, 14): b.set(x, 11, 3, 'white_concrete'); b.set(x, 11, 11, 'white_concrete')   # roof edge
    for z in range(3, 12): b.set(4, 11, z, 'white_concrete'); b.set(13, 11, z, 'white_concrete')
    for x in range(0, 4):                                  # terrace rail
        b.set(x, 6, 0, 'glass_pane'); b.set(x, 6, 11, 'glass_pane') if x < 4 else None
    for z in range(0, 12): b.set(0, 6, z, 'glass_pane')
    door(b, 6, 1, 0, 'dark_oak', 'south')
    for x in range(1, 12): b.set(x, 0, 1, 'polished_andesite')
    b.box(1, 0, 1, 11, 0, 9, 'birch_planks')
    for i in range(4): b.set(11 - i, 1 + i, 8, stairs('dark_oak', 'west'))
    b.set(11, 5, 8, None); b.set(10, 5, 8, None); b.set(9, 5, 8, None)
    b.set(2, 1, 8, 'white_wool'); b.set(3, 1, 8, 'white_wool'); b.set(2, 1, 7, 'gray_carpet') if False else None
    for x in range(15, 20):                               # pool + deck
        for z in range(2, 11):
            b.set(x, 0, z, 'water[level=0]' if 16 <= x <= 19 and 3 <= z <= 9 else 'dark_oak_planks')
    for x in range(15, 21):
        for z in (1, 11): b.set(x, 0, z, 'dark_oak_planks')
    for z in range(1, 12): b.set(20, 0, z, 'dark_oak_planks')
    for x in range(16, 20):
        for z in range(3, 10): b.set(x, -1, z, 'light_blue_concrete')
    for z in range(3, 10): b.set(16, -2, z, 'light_blue_concrete')
    b.set(14, 1, 4, 'white_wool'); b.set(14, 1, 7, 'white_wool')
    for x, z in ((15, 1), (20, 11)): b.set(x, 1, z, LANTERN)
    return b


def japanese_tea_house():
    b = B('Tea House', 'Houses', 'A raised tea house with curved dark roofs, paper-white walls, a veranda and a small garden with a pond.')
    W, D = 12, 10
    for x in range(-2, W + 3):                            # garden
        for z in range(-4, D + 3): b.set(x, 0, z, 'grass_block[snowy=false]')
    for x in range(W - 1, W + 3):
        for z in range(-4, -1): b.set(x, 0, z, 'water[level=0]')
    for x, z in ((-1, -3), (0, -2), (W + 2, D + 1)): b.set(x, 1, z, 'oak_leaves[distance=1,persistent=true]')
    for z in range(-4, 0): b.set(W // 2, 0, z, 'gravel'); b.set(W // 2 - 1, 0, z, 'gravel')
    for x, z in ((0, 0), (W, 0), (0, D), (W, D), (W // 2, 0), (W // 2, D)):
        b.set(x, 1, z, 'stripped_spruce_log[axis=y]')
    b.box(0, 2, 0, W, 2, D, 'spruce_planks')               # raised floor
    b.walls(1, 3, 1, W - 1, 5, D - 1, 'white_concrete')
    b.frame(1, 3, 1, W - 1, 5, D - 1, 'stripped_dark_oak_log[axis=y]')
    for x in range(2, W - 1, 3):
        for y in range(3, 6): b.set(x, y, 1, 'stripped_dark_oak_log[axis=y]'); b.set(x, y, D - 1, 'stripped_dark_oak_log[axis=y]')
    b.box(2, 3, 2, W - 2, 5, D - 2, 'air')
    b.set(W // 2, 3, 1, None); b.set(W // 2, 4, 1, None); b.set(W // 2 + 1, 3, 1, None); b.set(W // 2 + 1, 4, 1, None)
    for x in range(1, W): b.set(x, 6, 1, 'stripped_dark_oak_log[axis=x]'); b.set(x, 6, D - 1, 'stripped_dark_oak_log[axis=x]')
    for z in range(1, D): b.set(1, 6, z, 'stripped_dark_oak_log[axis=z]'); b.set(W - 1, 6, z, 'stripped_dark_oak_log[axis=z]')
    # hipped roof with turned-up corners
    for n in range(0, 5):
        x0, x1, z0, z1, y = -1 + n, W + 1 - n, -1 + n, D + 1 - n, 7 + n
        if x0 > x1 or z0 > z1: break
        for x in range(x0, x1 + 1): b.set(x, y, z0, stairs('dark_prismarine', 'south')); b.set(x, y, z1, stairs('dark_prismarine', 'north'))
        for z in range(z0 + 1, z1): b.set(x0, y, z, stairs('dark_prismarine', 'east')); b.set(x1, y, z, stairs('dark_prismarine', 'west'))
        for x in range(x0 + 1, x1):
            for z in range(z0 + 1, z1): b.set(x, y, z, 'dark_prismarine') if n == 4 else None
    for x, z in ((-1, -1), (W + 1, -1), (-1, D + 1), (W + 1, D + 1)): b.set(x, 8, z, slab('dark_prismarine'))
    b.box(3, 11, 3, W - 3, 11, D - 3, 'dark_prismarine')
    for x in range(3, W - 2): b.set(x, 12, D // 2, slab('dark_prismarine'))
    for x in (2, W - 2): b.set(x, 5, D // 2, HLANTERN)
    b.set(W // 2, 3, D // 2, 'spruce_slab[type=bottom,waterlogged=false]')
    for x, z in ((W // 2 - 1, D // 2), (W // 2 + 1, D // 2)): b.set(x, 3, z, 'green_carpet')
    for x in range(-1, W + 2): b.set(x, 2, -1, slab('spruce'))     # veranda
    for x in (W // 2, W // 2 + 1): b.set(x, 1, -2, stairs('spruce', 'south'))
    return b


def harbor_dock():
    b = B('Harbor Dock', 'Ships', 'A wooden harbor pier with a small sailboat tied up, crates, barrels, a crane and lanterns.')
    for x in range(-20, 3):                               # water around the pier
        for z in range(-6, 12): b.set(x, -1, z, 'water[level=0]')
    for x in range(-14, 3):
        for z in range(0, 5): b.set(x, 0, z, 'spruce_planks')
    for x in range(-14, 3, 4):
        for z in (0, 4):
            for y in range(-3, 2): b.set(x, y, z, 'spruce_log[axis=y]')
            b.set(x, 2, z, LANTERN) if x % 8 == 2 else None
    for x, z, s in ((-2, 1, 'barrel[facing=up,open=false]'), (-1, 1, 'barrel[facing=up,open=false]'), (-2, 2, 'barrel[facing=up,open=false]'),
                    (-6, 3, 'chest[facing=north,type=single,waterlogged=false]'), (-7, 3, 'spruce_planks'), (-7, 4, 'spruce_planks')):
        b.set(x, 1, z, s)
    for y in range(1, 8): b.set(-10, y, 2, 'spruce_log[axis=y]')       # crane
    for x in range(-13, -9): b.set(x, 8, 2, 'spruce_log[axis=x]')
    for y in range(4, 8): b.set(-13, y, 2, fence('spruce'))
    b.set(-13, 3, 2, 'barrel[facing=up,open=false]')
    # sailboat beside the pier
    bx, bz = -12, 7
    for x in range(bx - 5, bx + 6):
        half = 2 if abs(x - bx) < 4 else 1
        for z in range(bz - half, bz + half + 1):
            b.set(x, -1, z, 'oak_planks');
        b.set(x, 0, bz - half, 'oak_planks'); b.set(x, 0, bz + half, 'oak_planks')
    b.set(bx + 6, 0, bz, 'oak_planks'); b.set(bx - 6, 0, bz, 'oak_planks')
    for y in range(0, 10): b.set(bx, y, bz, 'spruce_fence[east=false,north=false,south=false,waterlogged=false,west=false]' if y else 'spruce_log[axis=y]')
    for y in range(2, 9):
        for x in range(bx + 1, bx + 1 + (9 - y) // 1):
            if x - bx <= (9 - y) * 0.7: b.set(x, y, bz, 'white_wool')
    b.set(bx, 10, bz, 'red_wool')
    return b


BUILDS = [christmas_tree, gingerbread_house, santas_workshop, snowman, giant_present, reindeer_stable, market_stall, sleigh,
          candy_cane_arch, ice_rink, tavern, wizard_tower, lighthouse, treehouse, stone_bridge, fountain, barn_silo, modern_villa,
          japanese_tea_house, harbor_dock]

if __name__ == '__main__':
    out, tsv = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    lines = []
    for f in BUILDS:
        b = f()
        bid = 'bb_' + f.__name__
        size, n = b.save(os.path.join(out, bid + '.nbt'))
        lines.append('\t'.join([bid, bid + '.nbt', b.name, b.cat, 'x'.join(map(str, size)), str(n), BY, 'Build Blueprint', 'https://modrinth.com/mod/build-blueprint']))
        print(f'{b.name:28} {b.cat:16} {"x".join(map(str, size)):10} {n} blocks')
    open(tsv, 'w').write('\n'.join(lines) + '\n')
