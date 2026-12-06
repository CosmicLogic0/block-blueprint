#!/usr/bin/env python3
"""Older Bedrock block names for the add-on's builds.

Builds are written with today's Bedrock block names. A newer Minecraft upgrades old names by itself when it loads a
structure, but an older one can't read names it doesn't know yet. So the add-on's structures are written with the
names of the oldest Minecraft it supports (1.20.80), and every newer game upgrades them on load.

This walks Bedrock's own block upgrade steps backwards (pmmp/BedrockBlockUpgradeSchema, CC0) from today down to the
target version, then checks the result against Mojang's block list of that version (Mojang/bedrock-samples
metadata/vanilladata_modules/mojang-blocks.json): states the old game doesn't have are dropped, missing ones get the
first allowed value, and a block the old game doesn't have at all gives None.

usage: downgrade.py <BedrockBlockUpgradeSchema dir> <mojang-blocks.json of the target version> <target e.g. 1.20.80>
                    <in.json: [[name, states], ...]> <out.json>
"""
import glob, json, os, sys


def ver(s):
    return tuple(int(x) for x in s.split('.')[:4]) + (0,) * (4 - len(s.split('.')[:4]))


def tagval(v):
    """schema values look like {"byte": 1} / {"int": 3} / {"string": "x"}"""
    if isinstance(v, dict) and len(v) == 1:
        (t, x), = v.items()
        return bool(x) if t == 'byte' else x
    return v


def same(a, b):
    return a == b or (isinstance(a, bool) and isinstance(b, int) and int(a) == b) or (isinstance(b, bool) and isinstance(a, int) and int(b) == a)


class Down:
    def __init__(self, schema_dir, blocks_json, target):
        self.target = ver(target)
        self.steps = []
        for f in sorted(glob.glob(os.path.join(schema_dir, 'nbt_upgrade_schema', '*.json'))):
            d = json.load(open(f))
            mv = (d['maxVersionMajor'], d['maxVersionMinor'], d['maxVersionPatch'], d['maxVersionRevision'])
            if mv[:3] > self.target[:3]:   # a step after the target version (its betas count as that version): undo it
                self.steps.append((mv, d))
        self.steps.sort(key=lambda s: s[0], reverse=True)   # newest first
        b = json.load(open(blocks_json))
        values = {p['name']: [v['value'] for v in p['values']] for p in b['block_properties']}
        self.blocks = {it['name']: {p['name']: values.get(p['name'], []) for p in it.get('properties', [])} for it in b['data_items']}

    # ---- one step backwards
    def undo(self, d, name, st):
        st = dict(st)
        # added properties: the old block didn't have them
        for prop in (d.get('addedProperties', {}).get(name) or {}):
            st.pop(prop, None)
        # renamed properties
        for old, new in (d.get('renamedProperties', {}).get(name) or {}).items():
            if new in st: st[old] = st.pop(new)
        # remapped values
        for prop, maps in (d.get('remappedPropertyValues', {}).get(name) or {}).items():
            maps = d.get('remappedPropertyValuesIndex', {}).get(maps, maps) if isinstance(maps, str) else maps
            for m in maps:
                if prop in st and same(st[prop], tagval(m['new'])):
                    st[prop] = tagval(m['old']); break
        # renamed ids
        for old, new in (d.get('renamedIds') or {}).items():
            if new == name: name = old; break
        # remapped states (old id + some states -> new id + states)
        for old, rules in (d.get('remappedStates') or {}).items():
            for r in rules:
                nn = r.get('newName')
                fl = r.get('newFlattenedName')
                if nn is not None:
                    if nn != name: continue
                    newst = {k: tagval(v) for k, v in (r.get('newState') or {}).items()}
                    if not all(k in st and same(st[k], v) for k, v in newst.items()): continue
                    for k in newst: st.pop(k, None)
                    st.update({k: tagval(v) for k, v in (r.get('oldState') or {}).items()})
                    for k in r.get('copiedState') or []: pass   # copied states keep their names
                    return old, st
                if fl is not None:
                    v = self.unflat(fl, name, old)
                    if v is None: continue
                    newst = {k: tagval(x) for k, x in (r.get('newState') or {}).items()}
                    if not all(k in st and same(st[k], x) for k, x in newst.items()): continue
                    for k in newst: st.pop(k, None)
                    st.update({k: tagval(x) for k, x in (r.get('oldState') or {}).items()})
                    st[fl['flattenedProperty']] = v
                    return old, st
        # flattened properties (old id + property -> one id per value)
        for old, fl in (d.get('flattenedProperties') or {}).items():
            v = self.unflat(fl, name, old)
            if v is not None:
                st[fl['flattenedProperty']] = v
                return old, st
        # removed properties: the old block had them (the check at the end fills in a value)
        return name, st

    def unflat(self, fl, name, old):
        pre, suf = fl.get('prefix', ''), fl.get('suffix', '')
        if not (name.startswith(pre) and name.endswith(suf)) or len(name) < len(pre) + len(suf): return None
        mid = name[len(pre):len(name) - len(suf)]
        inv = {}
        for k, v in (fl.get('flattenedValueRemaps') or {}).items():
            if v not in inv or k == 'default': inv[v] = k   # two old values for one name: the plain one
        val = inv.get(mid, mid)
        allowed = self.blocks.get(old, {}).get(fl['flattenedProperty'])
        if allowed is not None and val not in allowed: return None
        if allowed is None and mid not in inv and old not in self.blocks: return None
        return val

    # blocks an older game doesn't have: the nearest one it does (tried only when the real one is missing)
    SUBST = [('pale_oak_', 'birch_'), ('stripped_pale_oak_', 'stripped_birch_'), ('poplar_', 'birch_'), ('stripped_poplar_', 'stripped_birch_'),
             ('resin_brick', 'brick'), ('resin_bricks', 'brick_block'), ('chiseled_resin_bricks', 'brick_block'), ('resin_block', 'orange_terracotta'),
             ('creeper_head', 'skeleton_skull'), ('zombie_head', 'skeleton_skull'), ('player_head', 'skeleton_skull'), ('dragon_head', 'skeleton_skull'),
             ('piglin_head', 'skeleton_skull'), ('wither_skeleton_skull', 'skeleton_skull'), ('pale_moss_block', 'moss_block'),
             ('pale_moss_carpet', 'moss_carpet'), ('open_eyeblossom', 'poppy'), ('closed_eyeblossom', 'poppy'), ('cactus_flower', 'poppy'),
             ('wildflowers', 'pink_petals'), ('golden_dandelion', 'dandelion'), ('firefly_bush', 'azalea'), ('bush', 'fern'),
             ('short_dry_grass', 'deadbush'), ('tall_dry_grass', 'deadbush'), ('straw_bed', 'hay_block'),
             ('copper_bars', 'iron_bars'), ('copper_chain', 'chain'), ('copper_chain', 'iron_chain'), ('copper_lantern', 'lantern'),
             ('copper_torch', 'torch'), ('copper_chest', 'chest'), ('copper_golem_statue', 'copper_block'), ('lightning_rod', 'lightning_rod'),
             ('oak_shelf', 'bookshelf'), ('spruce_shelf', 'bookshelf'), ('birch_shelf', 'bookshelf'), ('jungle_shelf', 'bookshelf'),
             ('acacia_shelf', 'bookshelf'), ('dark_oak_shelf', 'bookshelf'), ('mangrove_shelf', 'bookshelf'), ('cherry_shelf', 'bookshelf'),
             ('bamboo_shelf', 'bookshelf'), ('crimson_shelf', 'bookshelf'), ('warped_shelf', 'bookshelf'), ('pale_oak_shelf', 'bookshelf'),
             ('poplar_shelf', 'bookshelf'), ('orange_poplar_leaves', 'acacia_leaves'), ('red_poplar_leaves', 'acacia_leaves'),
             ('yellow_poplar_leaves', 'birch_leaves'), ('leaf_litter', 'air'), ('pale_hanging_moss', 'air'), ('resin_clump', 'air')]

    def __call__(self, name, states):
        r = self.one(name, states)
        if r is not None: return r
        short = name.split(':', 1)[1]
        for pre in ('waxed_', 'exposed_', 'weathered_', 'oxidized_', 'waxed_exposed_', 'waxed_weathered_', 'waxed_oxidized_'):   # copper ages
            if short.startswith(pre) and ('copper' in short or 'lightning_rod' in short):
                short = short[len(pre):]
        for a, b in self.SUBST:
            if short.startswith(a):
                r = self.one('minecraft:' + b + short[len(a):], states)
                if r is not None: return r
        return None

    def one(self, name, states):
        st = dict(states)
        for _, d in self.steps:
            name, st = self.undo(d, name, st)
        props = self.blocks.get(name)
        if props is None: return None
        out = {}
        for k, allowed in props.items():
            v = st.get(k)
            if v is not None and allowed:
                hit = next((a for a in allowed if same(a, v)), None)
                out[k] = hit if hit is not None else allowed[0]
            else:
                out[k] = allowed[0] if allowed else v
        return [name, out]


def table(schema, blocks, target, bedrock_map):
    """{ name + JSON(states) as the add-on's builder writes them: [old name, old states] or None } for every Bedrock
    state renderer/bedrock-blocks.json can give."""
    down = Down(schema, blocks, target)
    out, pairs = {}, []
    for jid, e in bedrock_map.items():
        for v in e['m'].values():
            n = 'minecraft:' + (v[0] or jid[10:]); st = v[1] if len(v) > 1 else {}
            k = n + json.dumps(st, separators=(',', ':'))
            if k not in out: out[k] = down(n, st); pairs.append((n, st))
    out['minecraft:water{"liquid_depth":0}'] = ['minecraft:water', {'liquid_depth': 0}]
    return out, pairs


if __name__ == '__main__':
    schema, blocks, target, src, dst = sys.argv[1:6]
    if src.endswith('bedrock-blocks.json'):   # the whole table for the add-on builder
        out, pairs = table(schema, blocks, target, json.load(open(src)))
        json.dump(out, open(dst, 'w'))
        res = [out[n + json.dumps(s, separators=(',', ':'))] for n, s in pairs]
    else:
        down = Down(schema, blocks, target)
        pairs = json.load(open(src))
        res = [down(n, s) for n, s in pairs]
        json.dump(res, open(dst, 'w'))
    bad = sorted({n for (n, s), r in zip(pairs, res) if r is None})
    print(f'{len(pairs)} states, {len(bad)} block kinds the target version does not have', file=sys.stderr)
    if bad: print('  ' + ' '.join(bad), file=sys.stderr)
