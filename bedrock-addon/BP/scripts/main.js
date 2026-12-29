// Build Blueprint for Minecraft Bedrock.
// Pick a build (the 1,300+ builds that come with it, or any structure saved in the world), put it where you want it,
// then build it layer by layer: colored markers (and ghost blocks on newer versions) show where the blocks of the
// layer you're on go, a big yellow marker shows the next one, red shows a wrong or broken block, and the line above
// the hotbar says what to place, where, and how far along you are.
// Open the menu with the Blueprint item (paper + blue dye) or /bb:menu (Bedrock 1.21.100 and newer).
//
// One script for every Bedrock version from 1.20.80: features newer versions have are used when they're there.
import * as mc from '@minecraft/server';
import { ActionFormData, ModalFormData, FormCancelationReason } from '@minecraft/server-ui';
import { colorOf } from './colors.js';
import { rotateStates, rotatePos, flipStates } from './rotate.js';
import { GHOSTS } from './ghosts.js';
import { WOODS, STONES, COLORS, familyOf, sameIn, similar } from './swap.js';
import { BUILDS } from './builds.js';

const { world, system, BlockPermutation, MolangVariableMap, ItemStack } = mc;
const GameMode = mc.GameMode || {};
const V2 = !!(system.beforeEvents && system.beforeEvents.startup);   // script API 2 (Bedrock 1.21.90+): some form calls changed
const toggle = (f, text, on) => (V2 ? f.toggle(text, { defaultValue: on }) : f.toggle(text, on));
const textField = (f, text, hint, value) => (V2 ? f.textField(text, hint, value === undefined ? undefined : { defaultValue: value }) : f.textField(text, hint, value));

const TICKS = 10;          // markers and the hint line every half second
const RANGE = 32;          // markers this far from the player (Settings: 16, 32 or 48)
const rangeOf = (player) => { const r = player.getDynamicProperty('bb:range'); return typeof r === 'number' ? r : RANGE; };
const MAX_MARKERS = 300;   // per player, per half second
const CHECK = ['minecraft:cardinal_direction', 'minecraft:facing_direction', 'facing_direction', 'weirdo_direction', 'upside_down_bit',
  'pillar_axis', 'minecraft:vertical_half', 'direction', 'ground_sign_direction', 'door_hinge_bit', 'upper_block_bit',
  'head_piece_bit', 'minecraft:block_face', 'top_slot_bit', 'hanging', 'attached_bit', 'torch_facing_direction', 'lever_direction',
  'repeater_delay', 'output_subtract_bit'];   // settings you click in: repeater delay, comparator mode
const SKIP = new Set(['minecraft:air', 'minecraft:structure_void', 'minecraft:light_block_0', 'minecraft:piston_arm_collision',
  'minecraft:sticky_piston_arm_collision', 'minecraft:moving_block']);   // piston heads come with the piston

// ---------------------------------------------------------------- small helpers that work on every version
/** system.runJob where the game has it (1.21.20+), otherwise the same thing a few steps per tick. */
function runJob(gen) {
  if (typeof system.runJob === 'function') return system.runJob(gen);
  const id = system.runInterval(() => {   // a few milliseconds of work per tick, so the game never stalls
    const end = Date.now() + 4;
    do { let r; try { r = gen.next(); } catch (e) { r = { done: true }; } if (r.done) { system.clearRun(id); return; } } while (Date.now() < end);
  }, 1);
  return id;
}
function isCreative(player) {
  try { if (typeof player.getGameMode === 'function') return String(player.getGameMode()).toLowerCase() === 'creative'; } catch {}
  try { return player.matches({ gameMode: GameMode.creative ?? GameMode.Creative ?? 'creative' }); } catch { return false; }
}
/** Particles just for this player where the game can (newer versions), otherwise for everyone nearby. */
function particle(player, name, loc, vars) {
  try { if (typeof player.spawnParticle === 'function') player.spawnParticle(name, loc, vars); else player.dimension.spawnParticle(name, loc, vars); } catch {}
}
const bar = (player, text) => { try { player.onScreenDisplay.setActionBar(text); } catch {} };
const sound = (player, id) => { if (player.getDynamicProperty('bb:sounds') === false) return; try { player.playSound(id); } catch {} };

// ---------------------------------------------------------------- the build list
const INFO = new Map(BUILDS.map((b) => [b.id, b]));
/** Builds players copied from this world: { id: { name, by, n, size } }, kept with the world. */
let copied;
function copies() { if (!copied) { try { copied = JSON.parse(String(world.getDynamicProperty('bb:copies') || '{}')); } catch { copied = {}; } } return copied; }
function saveCopies() { try { world.setDynamicProperty('bb:copies', JSON.stringify(copied)); } catch {} }
function niceName(id) {
  if (INFO.has(id)) return INFO.get(id).name;
  if (id.startsWith('mybuilds:') && copies()[id]) return copies()[id].name;
  const p = id.includes(':') ? id.slice(id.indexOf(':') + 1) : id;
  return p.split('/').pop().replace(/[_-]+/g, ' ').replace(/\b\w/g, (c) => c.toUpperCase()).trim() || id;
}
/** Structures saved in this world (structure blocks, /structure save) - the player's own builds. */
function worldIds() {
  const m = world.structureManager, ids = new Set();
  try { if (typeof m.getWorldStructureIds === 'function') for (const id of m.getWorldStructureIds()) ids.add(id); } catch {}
  return [...ids].filter((id) => id.includes(':') && !id.startsWith('minecraft:') && !INFO.has(id)).sort((a, b) => niceName(a).localeCompare(niceName(b)));
}

// ---------------------------------------------------------------- builds (read from structures, kept in memory)
let hasType;   // can scripts read a block's type? (not on Bedrock 1.20.80) - found out on first use
const HAS_TYPE_NOW = () => { if (hasType === undefined) { try { hasType = 'type' in BlockPermutation.resolve('minecraft:stone'); } catch { hasType = true; } } return hasType; };
/** A structure block's name: its type on Bedrock 1.21+, on 1.20.80 found by testing the build's own block list. */
function permName(p, pal) {
  try { if (p.type) return p.type.id; } catch {}
  if (!pal) return undefined;
  for (const [name, states] of pal) { try { if (p.matches(name, states)) return name; } catch {} }
  for (const [name] of pal) { try { if (p.matches(name)) return name; } catch {} }
  try { if (p.matches('minecraft:air')) return 'minecraft:air'; } catch {}
  return undefined;
}
const builds = new Map();    // id -> { id, name, sx, sy, sz, layers: [[{x, y, z, name, states}]], total }
const loading = new Map();   // id -> [callbacks]

/** Reads a structure into a build, a bit every tick so the game doesn't stall. */
function loadBuild(id, done) {
  if (builds.has(id)) { done(builds.get(id)); return; }
  if (loading.has(id)) { loading.get(id).push(done); return; }
  loading.set(id, [done]);
  runJob((function* () {
    let b = null;
    try {
      const s = world.structureManager.get(id);
      const info = INFO.get(id), pal = info && info.p;
      if (s) {
        const { x: sx, y: sy, z: sz } = s.size;
        const layers = [];
        let n = 0;
        for (let y = 0; y < sy; y++) {
          const layer = [];
          for (let x = 0; x < sx; x++) for (let z = 0; z < sz; z++) {
            const p = s.getBlockPermutation({ x, y, z });
            const name = p && permName(p, pal);
            if (name && !SKIP.has(name) && !name.startsWith('bb:g_')) layer.push({ x, y, z, name, states: p.getAllStates() });
            if (++n % (HAS_TYPE_NOW() ? 1500 : 25) === 0) yield;
          }
          layers.push(layer);
        }
        b = { id, name: niceName(id), sx, sy, sz, layers, total: layers.reduce((a, l) => a + l.length, 0) };
        builds.set(id, b);
      }
    } catch (e) { console.warn('[Build Blueprint] could not read ' + id + ': ' + e); }
    for (const cb of loading.get(id) || []) cb(b);
    loading.delete(id);
  })());
}

// ---------------------------------------------------------------- swapped blocks: a build with some blocks changed
const blockKnown = new Map();
function blockExists(name) {
  let ok = blockKnown.get(name);
  if (ok === undefined) { try { BlockPermutation.resolve(name); ok = true; } catch { ok = false; } blockKnown.set(name, ok); }
  return ok;
}
/** A block's settings on another block: the ones both have (a stair stays turned the same way). */
function statesOn(name, states) {
  let d; try { d = BlockPermutation.resolve(name).getAllStates(); } catch { return {}; }
  const out = {};
  for (const [k, v] of Object.entries(states)) if (k in d) { try { BlockPermutation.resolve(name, { ...out, [k]: v }); out[k] = v; } catch {} }
  return { ...d, ...out };
}
const variants = new Map();   // build id + its swaps -> the build with them
/** The build of a session, with its swapped blocks. Undefined while it's still loading. */
function buildOf(s) {
  const b = s && builds.get(s.id);
  if (!b || !s.swaps || !Object.keys(s.swaps).length) return b;
  const key = s.id + JSON.stringify(s.swaps);
  let v = variants.get(key);
  if (!v) {
    const done = new Map();
    const layers = b.layers.map((l) => {
      const out = [];
      for (const c of l) {
        const to = s.swaps[c.name];
        if (to === undefined) { out.push(c); continue; }
        if (to === '') continue;   // left out
        const k = c.name + JSON.stringify(c.states); let st = done.get(k); if (!st) { st = statesOn(to, c.states); done.set(k, st); }
        out.push({ x: c.x, y: c.y, z: c.z, name: to, states: st });
      }
      return out;
    });
    v = { ...b, id: key, layers, total: layers.reduce((a, l) => a + l.length, 0) };
    if (variants.size > 20) variants.delete(variants.keys().next().value);
    variants.set(key, v);
  }
  return v;
}

// ---------------------------------------------------------------- the player's session (saved on the player)
// { id, dim, ox, oy, oz, turns, flip, locked, layer, done, part: { i, n } (co-op: floors i of n),
//   placed (it was locked once), pct, label (the player's own name for it), only (show just this kind of block),
//   swaps: { block in the build: block to use instead, '' = left out },
//   time (seconds built), auto (auto-build was used) }
const sessions = new Map();
const live = new Map();      // player id -> { placed, broken: [cells], brokenSaid, progressAt } (not saved)
function save(player) {
  const s = sessions.get(player.id);
  try { player.setDynamicProperty('bb:session', s ? JSON.stringify({ ...s, gl: undefined }) : undefined); } catch {}
}
/** Builds put aside: they keep their spot, layer and progress, and wait under "Builds here". */
const MAX_PARKED = 30;
const parked = (player) => readList(player, 'bb:parked').filter((x) => x && x.id);
const titleOf = (s) => s.label || niceName(s.id);
/** Puts the build you're on aside (if it was ever placed). Returns false when the list is full. */
function park(player) {
  const s = sessions.get(player.id);
  if (!s) return true;
  if (s.placed || s.locked) {
    const list = parked(player);
    if (list.length >= MAX_PARKED) { player.sendMessage(`§cYou have ${MAX_PARKED} builds here already.§r Take one off the list first (Blueprint > Builds here).`); return false; }
    beforeChange(player, s);
    writeList(player, 'bb:parked', [{ ...s, gl: undefined }, ...list]);
  } else beforeChange(player, s);
  grabs.delete(player.id); sessions.delete(player.id); save(player);
  return true;
}
function switchTo(player, i) {
  const list = parked(player), s = list[i];
  if (!s) return;
  list.splice(i, 1); writeList(player, 'bb:parked', list);   // first off the list, so there's room for the one you're on
  park(player);
  sessions.set(player.id, s); save(player); loadBuild(s.id, () => {});
  player.sendMessage(`§e${titleOf(s)}§r is back` + (s.locked ? `: layer ${s.layer + 1}.` : '.'));
}
function restore(player) {
  try {
    const raw = player.getDynamicProperty('bb:session');
    if (typeof raw === 'string') { const s = JSON.parse(raw); sessions.set(player.id, s); loadBuild(s.id, () => {}); }
  } catch {}
}

/** Small lists kept on the player (starred builds, the last ones used). */
function readList(player, key) { try { const v = JSON.parse(String(player.getDynamicProperty(key) || '[]')); return Array.isArray(v) ? v : []; } catch { return []; } }
function writeList(player, key, v) { try { player.setDynamicProperty(key, JSON.stringify(v)); } catch {} }
/** The dimension a build is in (builds from before 1.1.0 don't say: then it's the one the player is in). */
function dimOf(player, s) { if (!s.dim) s.dim = player.dimension.id; return s.dim === player.dimension.id ? player.dimension : world.getDimension(s.dim); }
const DIM_NAMES = { 'minecraft:overworld': 'the Overworld', 'minecraft:nether': 'the Nether', 'minecraft:the_end': 'the End' };

/** Size on the ground after turning. */
function footprint(b, turns) { return turns % 2 ? { w: b.sz, d: b.sx } : { w: b.sx, d: b.sz }; }

/** A block of the build where it goes in the world (turned), and its turned states. */
function worldCell(s, b, c) {
  const p = rotatePos(s.flip ? b.sx - 1 - c.x : c.x, c.z, b.sx, b.sz, s.turns);
  const st = s.flip ? flipStates(c.states, c.name) : c.states;
  return { x: s.ox + p.x, y: s.oy + c.y, z: s.oz + p.z, name: c.name, states: s.turns ? rotateStates(st, s.turns, c.name) : st };
}

/** Puts the build in front of the player, turned to face them. */
function placeInFront(player, s, b) {
  const r = player.getRotation().y;   // 0 = south, 90 = west, 180 = north, -90 = east
  const face = Math.round((((r % 360) + 360) % 360) / 90) % 4;   // 0 S, 1 W, 2 N, 3 E
  const loc = player.location, px = Math.floor(loc.x), py = Math.floor(loc.y), pz = Math.floor(loc.z);
  s.turns = (face + 2) % 4;   // the build's front looks back at the player
  const { w, d } = footprint(b, s.turns);
  const gap = 2;
  if (face === 0) { s.ox = px - Math.floor(w / 2); s.oz = pz + gap; }
  else if (face === 2) { s.ox = px - Math.floor(w / 2); s.oz = pz - gap - d + 1; }
  else if (face === 1) { s.ox = px - gap - w + 1; s.oz = pz - Math.floor(d / 2); }
  else { s.ox = px + gap; s.oz = pz - Math.floor(d / 2); }
  s.oy = py;
  s.dim = player.dimension.id;
}

// ---------------------------------------------------------------- moving a build
const moves = new Map();   // player id -> { back: [spots], fwd: [spots] }: undo and redo for moving
const grabs = new Map();   // player id -> { since } while the build follows where they look
const spot = (s) => ({ dim: s.dim, ox: s.ox, oy: s.oy, oz: s.oz, turns: s.turns, flip: s.flip });
/** Call before a build moves: remembers where it was, and takes its ghost blocks away. */
function moved(player, s) {
  beforeChange(player, s);
  let m = moves.get(player.id);
  if (!m || m.of !== s.id) { m = { of: s.id, back: [], fwd: [] }; moves.set(player.id, m); }
  m.back.push(spot(s)); if (m.back.length > 50) m.back.shift();
  m.fwd = [];
}
function undoMove(player, s, redo) {
  const m = moves.get(player.id), from = m && (redo ? m.fwd : m.back);
  if (!from || !from.length || m.of !== s.id) return false;
  beforeChange(player, s);
  (redo ? m.back : m.fwd).push(spot(s));
  Object.assign(s, from.pop()); save(player);
  return true;
}
/** Turns around the middle, so the build stays where it is. */
function turnBuild(s, b) {
  const { w, d } = footprint(b, s.turns);
  s.ox += Math.floor((w - d) / 2); s.oz += Math.floor((d - w) / 2); s.turns = (s.turns + 1) % 4;
}
/** Sets it down on the ground: straight down (or up) until the bottom rests on the block under its middle. */
function toGround(player, s, b) {
  const dim = dimOf(player, s), { w, d } = footprint(b, s.turns), x = s.ox + Math.floor(w / 2), z = s.oz + Math.floor(d / 2);
  const solid = (y) => { const blk = dim.getBlock({ x, y, z }); if (!blk) throw new Error('not loaded'); return !isEmpty(blk); };
  try {
    let y = s.oy;
    if (solid(y)) { for (let i = 0; i < 100 && solid(y); i++) y++; } else for (let i = 0; i < 200 && !solid(y - 1); i++) y--;
    return y;
  } catch { return s.oy; }
}
/** While grabbed, the build's middle follows the spot the player looks at. */
function followLook(player, s, b) {
  const { w, d } = footprint(b, s.turns);
  let hit; try { hit = player.getBlockFromViewDirection({ maxDistance: 60, includeLiquidBlocks: true, includePassableBlocks: false }); } catch {}
  let x, y, z;
  if (hit && hit.block) { ({ x, y, z } = hit.block.location || hit.block); const side = { North: [0, -1], South: [0, 1], East: [1, 0], West: [-1, 0] }[hit.face]; if (hit.face === 'Up') y++; else if (side) { x += side[0]; z += side[1]; } }
  else {   // nothing there: a bit ahead, on the player's height
    const far = Math.max(8, Math.ceil(Math.max(w, d) / 2) + 6), yaw = (player.getRotation().y * Math.PI) / 180;
    x = Math.floor(player.location.x - Math.sin(yaw) * far); z = Math.floor(player.location.z + Math.cos(yaw) * far); y = Math.floor(player.location.y);
  }
  s.dim = player.dimension.id; s.ox = x - Math.floor(w / 2); s.oy = y; s.oz = z - Math.floor(d / 2);
}
function grab(player, s) {
  moved(player, s); s.locked = false; save(player);
  grabs.set(player.id, { since: system.currentTick });
  player.sendMessage('§eThe build follows where you look.§r Use the Blueprint to set it down, or sneak and use it to turn it.');
}

/** Co-op "split by floors": which layers this player builds (about the same number of blocks each). */
function partLayers(b, part) {
  if (!part || part.n <= 1) return [0, b.sy - 1];
  const per = b.total / part.n;
  let acc = 0, start = 0, i = 0;
  const bounds = [];
  for (let y = 0; y < b.sy; y++) {
    acc += (b.layers[y] || []).length;
    if (acc >= per * (i + 1) && i < part.n - 1) { bounds.push([start, y]); start = y + 1; i++; }
  }
  bounds.push([start, b.sy - 1]);
  while (bounds.length < part.n) bounds.push([b.sy, b.sy - 1]);   // more builders than floors: nothing left
  return bounds[Math.min(part.i, bounds.length - 1)];
}
function firstLayer(b, s) {
  const [lo, hi] = partLayers(b, s.part);
  let y = lo;
  while (y < hi && !(b.layers[y] || []).length) y++;
  return y;
}

// flowing water / lava turn into still ones; powered / unpowered repeaters and comparators are the same block
const base = (n) => n.replace('minecraft:flowing_', 'minecraft:').replace(/^minecraft:(un)?powered_(repeater|comparator)$/, 'minecraft:$2');
const flowing = (n) => n.replace('minecraft:', 'minecraft:flowing_');
/** The block's name. Bedrock 1.20.80 scripts can't read it, so there it's looked up by testing names. */
function blockName(block) {
  if (!block) return undefined;
  if (block.typeId !== undefined) return block.typeId;
  return undefined;
}
function sameBlock(block, name) {
  const id = blockName(block);
  if (id !== undefined) return base(id) === base(name);
  try { const p = block.permutation; return p.matches(name) || (/(water|lava)$/.test(name) && p.matches(flowing(name))); } catch { return false; }
}
// grass needs Silk Touch and turns into dirt when something is on top of it: there plain dirt is fine too
const GRASSY = new Set(['minecraft:grass_block', 'minecraft:grass', 'minecraft:grass_path', 'minecraft:dirt_with_roots', 'minecraft:farmland', 'minecraft:podzol', 'minecraft:mycelium']);
function matches(block, cell) {
  if (!block) return false;
  if (!sameBlock(block, cell.name)) return GRASSY.has(cell.name) && sameBlock(block, 'minecraft:dirt');
  const have = block.permutation.getAllStates();
  for (const k of CHECK) if (k in cell.states && k in have && have[k] !== cell.states[k]) return false;
  return true;
}
const isGhost = (block) => GHOSTS.size > 0 && !!block && String(blockName(block) || '').startsWith('bb:g_');
function isEmpty(block) { return !block || block.isAir || block.isLiquid || isGhost(block); }

// ---------------------------------------------------------------- ghost blocks (Bedrock 1.21.100+): a small, see-past
// copy of each block that goes in an empty spot of the layer you're on (bb:g_<name>, drawn with the block's own
// textures). They can't be touched or walked into, and placing the real block simply replaces them.
const ghostPerms = new Map();
function ghostFor(name) {
  const short = name.replace('minecraft:', '');
  if (!GHOSTS.has(short)) return null;
  let p = ghostPerms.get(short);
  if (p === undefined) { try { p = BlockPermutation.resolve('bb:g_' + short); } catch { p = null; } ghostPerms.set(short, p); }
  return p;
}
const ghostsOn = (player) => GHOSTS.size > 0 && player.getDynamicProperty('bb:ghosts') !== false;
/** Takes the ghost blocks of these layers ([from, to]) away: when you change layer, move or remove the build. */
function clearGhosts(dim, s, b, range) {
  if (!b || !range || !GHOSTS.size) return;
  const [from, to] = range;
  const cells = [];
  for (let y = from; y <= to; y++) for (const c of b.layers[y] || []) cells.push(worldCell(s, b, c));
  const air = BlockPermutation.resolve('minecraft:air');
  runJob((function* () {
    let n = 0;
    for (const wc of cells) { try { const blk = dim.getBlock(wc); if (isGhost(blk)) blk.setPermutation(air); } catch {} if (++n % 200 === 0) yield; }
  })());
}
// which layers are shown: just the one you're on, the next two as well, or the whole build
const VIEWS = { one: 'this layer', three: 'this layer and the next 2', all: 'the whole build' };
const viewOf = (player) => { const v = player.getDynamicProperty('bb:view'); return VIEWS[v] ? v : 'one'; };
function shownLayers(player, s, b) {
  const v = viewOf(player), [lo, hi] = partLayers(b, s.part);
  return v === 'all' ? [lo, hi] : [s.layer, v === 'three' ? Math.min(hi, s.layer + 2) : s.layer];
}
/** The other layers of the view: their ghost blocks (or markers) are put up in the background, nearest to the player. */
function showOthers(player, s, b, st, ghosts) {
  if (viewOf(player) === 'one' || st.others || (st.othersAt && Date.now() - st.othersAt < (ghosts ? 1500 : 0))) return;
  const [from, to] = shownLayers(player, s, b), dim = dimOf(player, s), l = player.location, reach = rangeOf(player), sig = JSON.stringify(spot(s)) + s.layer + s.only;
  st.others = true;
  runJob((function* () {
    let n = 0, put = 0, marks = 0;
    try {
      for (let d = 1; d <= to - from && put < 900 && marks < 200; d++) for (const y of [s.layer + d, s.layer - d]) {
        if (y < from || y > to) continue;
        for (const c of b.layers[y] || []) {
          if (sessions.get(player.id) !== s || live.get(player.id) !== st || JSON.stringify(spot(s)) + s.layer + s.only !== sig) return;   // moved on meanwhile
          if (s.only && c.name !== s.only) continue;
          const wc = worldCell(s, b, c);
          if (Math.abs(wc.x - l.x) > reach || Math.abs(wc.z - l.z) > reach || Math.abs(wc.y - l.y) > reach) continue;
          if (++n % 250 === 0) yield;
          let blk; try { blk = dim.getBlock(wc); } catch {}
          if (!blk || !blk.isAir) continue;
          if (ghosts) { const g = ghostFor(c.name); if (g && put < 900) { try { blk.setPermutation(g); put++; } catch {} } }
          else if (marks++ < 200) particle(player, 'bb:ghost', { x: wc.x + 0.5, y: wc.y + 0.5, z: wc.z + 0.5 }, colorVars(c.name, 0.35));
        }
      }
    } finally { st.others = false; st.othersAt = Date.now(); }
  })());
}
/** Call before changing where the build is or which layer is shown. */
function beforeChange(player, s) {
  const b = s && buildOf(s);
  if (b && s.gl !== undefined) { clearGhosts(dimOf(player, s), { ...s }, b, s.gl); s.gl = undefined; }
  live.delete(player.id);
}

// ---------------------------------------------------------------- markers + hint line, every half second
const molang = new Map();
function colorVars(name, a) {
  const k = name + a;
  let m = molang.get(k);
  if (!m) { const c = colorOf(name); m = new MolangVariableMap(); m.setColorRGBA('variable.color', { red: c[0], green: c[1], blue: c[2], alpha: a }); molang.set(k, m); }
  return m;
}
let YELLOW, RED, GREEN;   // made on first use (not allowed while the world is still starting)
function fixed() {
  if (!YELLOW) {
    YELLOW = new MolangVariableMap(); YELLOW.setColorRGBA('variable.color', { red: 1, green: 0.9, blue: 0.2, alpha: 0.9 });
    RED = new MolangVariableMap(); RED.setColorRGBA('variable.color', { red: 1, green: 0.15, blue: 0.15, alpha: 0.9 });
    GREEN = new MolangVariableMap(); GREEN.setColorRGBA('variable.color', { red: 0.2, green: 1, blue: 0.3, alpha: 0.9 });
  }
}

function dirWords(player, x, y, z) {
  const l = player.location, dx = x + 0.5 - l.x, dz = z + 0.5 - l.z, dy = y - Math.floor(l.y);
  const yaw = (player.getRotation().y * Math.PI) / 180, fx = -Math.sin(yaw), fz = Math.cos(yaw);
  const ahead = Math.round(dx * fx + dz * fz), right = Math.round(dx * -fz + dz * fx);
  const out = [];
  if (ahead) out.push(Math.abs(ahead) + (ahead > 0 ? ' ahead' : ' behind'));
  if (right) out.push(Math.abs(right) + (right > 0 ? ' right' : ' left'));
  if (dy) out.push(Math.abs(dy) + (dy > 0 ? ' up' : ' down'));
  return out.length ? out.join(', ') : 'right here';
}
// Bedrock's names for some blocks aren't what players call them
const NAMES = { stone_stairs: 'Cobblestone Stairs', normal_stone_stairs: 'Stone Stairs', normal_stone_slab: 'Stone Slab', brick_block: 'Bricks', nether_brick: 'Nether Bricks', red_nether_brick: 'Red Nether Bricks',
  end_bricks: 'End Stone Bricks', end_brick_stairs: 'End Stone Brick Stairs', wooden_door: 'Oak Door', trapdoor: 'Oak Trapdoor', fence_gate: 'Oak Fence Gate', wooden_button: 'Oak Button', wooden_pressure_plate: 'Oak Pressure Plate',
  standing_sign: 'Oak Sign', wall_sign: 'Oak Sign', grass_path: 'Dirt Path', hardened_clay: 'Terracotta', golden_rail: 'Powered Rail', web: 'Cobweb', waterlily: 'Lily Pad', deadbush: 'Dead Bush', lit_pumpkin: "Jack o'Lantern",
  reeds: 'Sugar Cane', melon_block: 'Melon', noteblock: 'Note Block', undyed_shulker_box: 'Shulker Box', slime: 'Slime Block', magma: 'Magma Block', quartz_ore: 'Nether Quartz Ore', dirt_with_roots: 'Rooted Dirt',
  end_stone_brick_slab: 'End Stone Brick Slab', snow: 'Snow Block', snow_layer: 'Snow', silver_glazed_terracotta: 'Light Gray Glazed Terracotta', frame: 'Item Frame', glow_frame: 'Glow Item Frame', unlit_redstone_torch: 'Redstone Torch' };
const labels = new Map();
function label(id) {
  let t = labels.get(id);
  if (t === undefined) {
    const n = id.replace('minecraft:', '');
    t = NAMES[n] || (/_double_slab$/.test(n) ? label(n.replace('_double_slab', '_slab')) + ' (double)' : /_(standing|wall)_sign$/.test(n) ? niceName(n.replace(/_(standing|wall)_sign$/, '_sign').replace('darkoak', 'dark_oak')) : niceName(n));
    labels.set(id, t);
  }
  return t;
}

/** Every few seconds: how much of the whole build (your part of it) is placed, and which finished blocks got broken. */
function progressScan(player, s, b) {
  const st = live.get(player.id) || {};
  live.set(player.id, st);
  if (st.scanning || (st.at && Date.now() - st.at < 4000)) return;
  st.scanning = true;
  const dim = dimOf(player, s), [lo, hi] = partLayers(b, s.part);
  runJob((function* () {
    let placed = 0, all = 0, n = 0;
    const broken = [];
    for (let y = lo; y <= hi; y++) for (const c of b.layers[y] || []) {
      all++;
      const wc = worldCell(s, b, c);
      let blk; try { blk = dim.getBlock(wc); } catch {}
      if (matches(blk, wc)) placed++;
      else if (y < s.layer && blk) broken.push(wc);   // a layer you already finished
      if (++n % 400 === 0) yield;
    }
    st.placed = placed; st.all = all; st.at = Date.now(); st.scanning = false;
    const pct = all ? Math.floor((placed * 100) / all) : 0;
    if (s.pct !== pct && sessions.get(player.id) === s) { s.pct = pct; save(player); }
    const before = st.broken ? st.broken.length : 0;
    st.broken = broken.slice(0, 50);
    if (broken.length > before && player.getDynamicProperty('bb:brokenWarn') !== false) {
      sound(player, 'note.bell');
      player.sendMessage(broken.length === 1
        ? `§cYou broke part of your build:§r ${label(broken[0].name)}. The red marker shows where it goes back.`
        : `§c${broken.length} blocks of your build were broken.§r The red markers show where they go back.`);
    }
  })());
}

function tick(player) {
  fixed();
  const c = copying.get(player.id);
  if (c) { copyTick(player, c); return; }
  const s = sessions.get(player.id);
  if (!s) return;
  const b = buildOf(s);
  if (!b) { loadBuild(s.id, () => {}); return; }
  const dim = dimOf(player, s), l = player.location;
  if (dim.id !== player.dimension.id) {   // the build is in another dimension: nothing to show here
    if (s.gl !== undefined) { clearGhosts(dim, { ...s }, b, s.gl); s.gl = undefined; }
    bar(player, `§e${titleOf(s)}§r is in ${DIM_NAMES[s.dim] || 'another dimension'}`);
    return;
  }
  const reach = rangeOf(player), near = (c) => Math.abs(c.x - l.x) <= reach && Math.abs(c.y - l.y) <= reach && Math.abs(c.z - l.z) <= reach;
  if (!s.locked) {   // not placed yet: outline of the box + the bottom layer
    const held = grabs.has(player.id);
    if (held) followLook(player, s, b);
    const { w, d } = footprint(b, s.turns);
    let n = 0;
    for (let i = 0; i <= w; i += 2) for (const z of [0, d]) for (const y of [0, b.sy]) { if (n++ > MAX_MARKERS) break; particle(player, 'bb:ghost', { x: s.ox + i, y: s.oy + y, z: s.oz + z }, YELLOW); }
    for (let i = 0; i <= d; i += 2) for (const x of [0, w]) for (const y of [0, b.sy]) { if (n++ > MAX_MARKERS) break; particle(player, 'bb:ghost', { x: s.ox + x, y: s.oy + y, z: s.oz + i }, YELLOW); }
    for (let i = 0; i <= b.sy; i += 2) for (const x of [0, w]) for (const z of [0, d]) { if (n++ > MAX_MARKERS) break; particle(player, 'bb:ghost', { x: s.ox + x, y: s.oy + i, z: s.oz + z }, YELLOW); }
    for (const c of b.layers[0] || []) { if (n++ > MAX_MARKERS) break; const wc = worldCell(s, b, c); particle(player, 'bb:ghost', { x: wc.x + 0.5, y: wc.y + 0.5, z: wc.z + 0.5 }, colorVars(c.name, 0.75)); }
    bar(player, held ? `§e${titleOf(s)}§r  ·  ${s.ox}, ${s.oy}, ${s.oz}  ·  use the Blueprint to set it down, sneak + use to turn` : `§e${titleOf(s)}§r  ·  not placed yet  ·  use the Blueprint to move, turn or place it`);
    return;
  }
  progressScan(player, s, b);
  const st = live.get(player.id) || {};
  for (const wc of st.broken || []) particle(player, 'bb:wrong', { x: wc.x + 0.5, y: wc.y + 0.5, z: wc.z + 0.5 }, RED);
  const [, hi] = partLayers(b, s.part);
  countTime(player, s, b, st);
  // building: the layer you're on
  const layer = b.layers[s.layer] || [];
  const ghosts = ghostsOn(player);
  const [from, to] = shownLayers(player, s, b);
  if (!ghosts || !s.gl || s.gl[0] !== from || s.gl[1] !== to) {   // the layers shown changed: put away the ghosts that aren't in the view any more
    if (s.gl) { if (ghosts) { if (s.gl[0] < from) clearGhosts(dim, { ...s }, b, [s.gl[0], Math.min(s.gl[1], from - 1)]); if (s.gl[1] > to) clearGhosts(dim, { ...s }, b, [Math.max(s.gl[0], to + 1), s.gl[1]]); } else clearGhosts(dim, { ...s }, b, s.gl); }
    s.gl = ghosts ? [from, to] : undefined;
  }
  showOthers(player, s, b, st, ghosts);
  let left = 0, hidden = 0, wrong = 0, best = null, bestD = 1e9, shown = 0, budget = 200;
  for (const c of layer) {
    const wc = worldCell(s, b, c);
    let blk; try { blk = dim.getBlock(wc); } catch { blk = undefined; }
    if (blk && matches(blk, wc)) continue;
    left++;
    if (s.only && c.name !== s.only) { hidden++; continue; }
    const bad = blk && !isEmpty(blk);
    if (bad) wrong++;
    const dd = (wc.x + 0.5 - l.x) ** 2 + (wc.y - l.y) ** 2 + (wc.z + 0.5 - l.z) ** 2;
    if (dd < bestD) { bestD = dd; best = wc; }
    let ghost = isGhost(blk);
    if (ghosts && blk && blk.isAir && budget > 0) { const g = ghostFor(c.name); if (g) { try { blk.setPermutation(g); ghost = true; budget--; } catch {} } }
    if (ghost && !ghosts) { try { blk.setPermutation(BlockPermutation.resolve('minecraft:air')); } catch {} ghost = false; }
    if (!ghost && shown < MAX_MARKERS && near(wc)) { shown++; particle(player, bad ? 'bb:wrong' : 'bb:ghost', { x: wc.x + 0.5, y: wc.y + 0.5, z: wc.z + 0.5 }, bad ? RED : colorVars(c.name, 0.8)); }
  }
  if (left === 0) {   // layer done: next one, or the whole build (your part) is done
    if (s.layer < hi) {
      s.layer++;
      while (s.layer < hi && !(b.layers[s.layer] || []).length) s.layer++;
      save(player);
      sound(player, 'random.orb');
      bar(player, `§aLayer done!§r Now layer ${s.layer + 1} of ${b.sy}`);
    } else if (!s.done) {
      s.done = true; s.pct = 100; save(player);
      const count = s.part && s.part.n > 1 ? st.all || b.total : b.total;
      if (!s.listed) { s.listed = true; save(player); writeList(player, 'bb:finished', [{ name: titleOf(s), n: count, t: s.auto ? 0 : Math.round(s.time || 0), a: s.auto || undefined }, ...readList(player, 'bb:finished')].slice(0, 100)); }
      if (!s.auto && s.time >= 60) player.sendMessage(`§a${titleOf(s)} is finished!§r ${count} blocks in ${clock(s.time)}, about ${Math.round(count / (s.time / 60))} a minute.`);
      sound(player, 'random.levelup');
      const part = s.part && s.part.n > 1 ? `Your part (${s.part.i + 1} of ${s.part.n}) is done` : `${b.total} blocks`;
      try { player.onScreenDisplay.setTitle('§aBuild complete!', { subtitle: part, fadeInDuration: 10, stayDuration: 60, fadeOutDuration: 20 }); } catch {}
    }
    return;
  }
  if (s.only && left === hidden) {   // all of that kind are placed on this layer: show the rest
    player.sendMessage(`§aAll the ${label(s.only)} on this layer is placed.§r Showing every block again.`); s.only = undefined; save(player);
  }
  if (!st.ids) { st.ids = new Set(); for (const l2 of b.layers) for (const c of l2) st.ids.add(itemOfName(b, c)); }
  refillHand(player, s, b, st, best);
  showChests(player, s, b, st);
  if (best) particle(player, 'bb:next', { x: best.x + 0.5, y: best.y + 0.5, z: best.z + 0.5 }, YELLOW);
  const placed = layer.length - left;
  const pct = st.all ? `  ·  ${Math.floor((st.placed * 100) / st.all)}% done` : '';
  if (player.getDynamicProperty('bb:hint') !== false) bar(player, `Layer ${s.layer + 1}/${b.sy}  ·  ${placed}/${layer.length}${pct}` + (best ? `  ·  Next: §e${label(best.name)}§r ${dirWords(player, best.x, best.y, best.z)}` : '') + (wrong ? `  ·  §c${wrong} wrong (red)§r` : ''));
}

system.runInterval(() => {   // a grabbed build follows smoothly between the half-second updates
  for (const [id] of grabs) {
    const p = world.getAllPlayers().find((x) => x.id === id), s = p && sessions.get(id), b = s && buildOf(s);
    if (!b || s.locked) { grabs.delete(id); continue; }
    try { followLook(p, s, b); } catch {}
  }
}, 3);
system.runInterval(() => {
  for (const p of world.getAllPlayers()) { try { tick(p); } catch (e) { /* one bad tick shouldn't stop the markers */ } }
}, TICKS);

// ---------------------------------------------------------------- what the build needs
function itemFor(c) {
  try { const st = BlockPermutation.resolve(c.name, c.states).getItemStack(1); if (st) return { id: st.typeId, max: st.maxAmount || 64 }; } catch {}
  return { id: c.name, max: 64 };
}
/** Adds what's in a container (and in the boxes and bundles in it, where the game lets scripts look). */
function countIn(c, have) {
  for (let i = 0; i < c.size; i++) {
    const it = c.getItem(i);
    if (!it) continue;
    have.set(it.typeId, (have.get(it.typeId) || 0) + it.amount);
    try { const q = it.getComponent('minecraft:inventory'); if (q && q.container) countIn(q.container, have); } catch {}
  }
}
function needs(player, s, b, onlyLayer) {
  const want = new Map();
  const dim = s.dim ? dimOf(player, s) : player.dimension;
  const [lo, hi] = partLayers(b, s.part);
  const layers = onlyLayer ? [b.layers[s.layer] || []] : b.layers.slice(lo, hi + 1);
  const items = new Map();
  for (const layer of layers) for (const c of layer) {
    const wc = worldCell(s, b, c);
    let blk; try { blk = dim.getBlock(wc); } catch {}
    if (s.locked && blk && matches(blk, wc)) continue;
    const k = c.name + JSON.stringify(c.states);
    let it = items.get(k); if (!it) { it = itemFor(c); items.set(k, it); }
    const w = want.get(it.id) || { need: 0, max: it.max };
    w.need++; want.set(it.id, w);
  }
  const have = new Map();
  try {
    const inv = player.getComponent('minecraft:inventory').container;
    countIn(inv, have);
  } catch {}
  const boxes = inChests(player);
  return [...want.entries()].sort((a, b) => b[1].need - a[1].need).map(([id, w]) => ({ id, need: w.need, max: w.max, have: have.get(id) || 0, chest: boxes.get(id) || 0 }));
}
/** "3 stacks + 12" / "12" */
const stacks = (n, max) => (max < 16 || n < max ? String(n) : `${Math.floor(n / max)} stack${n >= 2 * max ? 's' : ''}${n % max ? ' + ' + (n % max) : ''}`);
/** How much to carry for a gather run, like the mod's checklist. */
function carry(rows, packed) {
  let slots = 0;
  for (const r of rows) if (!packed.has(r.id)) slots += Math.ceil(Math.max(0, r.need - r.have) / r.max);
  if (!slots) return 'Everything is packed!';
  if (slots <= 27) return `To carry: ${slots} stack${slots === 1 ? '' : 's'} - fits in your inventory`;
  const boxes = Math.ceil(slots / 27);
  return `To carry: ${slots} stacks - ${boxes} shulker box${boxes === 1 ? '' : 'es'}`;
}

// ---------------------------------------------------------------- chests: which ones hold blocks you need
// Only chests, barrels and the like that the player opened. { d: dimension, x, y, z, c: { item: count } } on the player.
const MAX_CHESTS = 80;
const chestsOf = (player) => readList(player, 'bb:chests').filter((c) => c && c.c);
function writeChests(player, list) {
  let l = list.slice(0, MAX_CHESTS);
  while (JSON.stringify(l).length > 30000) l = l.slice(0, -5);   // what fits on a player
  writeList(player, 'bb:chests', l);
}
/** The container in a block, or undefined (also when it's not loaded). */
function boxAt(dim, at) { try { const blk = dim.getBlock(at); const q = blk && blk.getComponent('minecraft:inventory'); return q && q.container; } catch { return undefined; } }
function contents(c) { const m = new Map(); countIn(c, m); return Object.fromEntries(m); }
/** Remembers a chest the player opened. A double chest is one container seen from two blocks: kept once. */
function rememberChest(player, block) {
  const at = { x: block.x, y: block.y, z: block.z }, box = boxAt(block.dimension, at);
  if (!box || box.size < 5) return false;
  const c = contents(box), sig = JSON.stringify(c), d = block.dimension.id;
  const list = chestsOf(player).filter((o) => !(o.d === d && ((o.x === at.x && o.y === at.y && o.z === at.z)
    || (box.size === 54 && o.y === at.y && Math.abs(o.x - at.x) + Math.abs(o.z - at.z) === 1 && (boxAt(block.dimension, o) || {}).size === 54 && JSON.stringify(contents(boxAt(block.dimension, o))) === sig))));
  writeChests(player, [{ d, ...at, c }, ...list]);
  return true;
}
/** Looks again into the chests that are close enough to see, forgets the ones that are gone. */
function refreshChests(player) {
  const list = [], old = chestsOf(player);
  for (const o of old) {
    if (o.d !== player.dimension.id) { list.push(o); continue; }
    let blk; try { blk = player.dimension.getBlock(o); } catch {}
    if (!blk) { list.push(o); continue; }   // too far away: as it was last seen
    const box = boxAt(player.dimension, o);
    if (box) list.push({ ...o, c: contents(box) });
  }
  if (JSON.stringify(list) !== JSON.stringify(old)) writeChests(player, list);
  return list;
}
function inChests(player) {
  const m = new Map();
  for (const o of chestsOf(player)) for (const [k, n] of Object.entries(o.c)) m.set(k, (m.get(k) || 0) + n);
  return m;
}
const REACH = 8;   // "Take" works on chests this close
const chestDist = (player, o) => Math.hypot(o.x + 0.5 - player.location.x, o.y + 0.5 - player.location.y, o.z + 0.5 - player.location.z);
/** Moves what the build still needs from the chests around the player into their inventory. Returns [blocks, chests, full]. */
function takeFrom(player, s, b, onlyLayer) {
  const want = new Map(needs(player, s, b, onlyLayer).map((r) => [r.id, r.need - r.have]).filter(([, n]) => n > 0));
  const inv = player.getComponent('minecraft:inventory').container;
  let got = 0, from = 0, full = false;
  for (const o of refreshChests(player)) {
    if (o.d !== player.dimension.id || chestDist(player, o) > REACH) continue;
    const box = boxAt(player.dimension, o); let any = false;
    if (!box) continue;
    for (let i = 0; i < box.size && !full; i++) {
      const it = box.getItem(i), n = it && want.get(it.typeId);
      if (!n || n <= 0) continue;
      const before = it.amount, rest = box.transferItem(i, inv), moved = before - (rest ? rest.amount : 0);
      if (rest) full = true;
      if (moved > 0) { want.set(it.typeId, n - moved); got += moved; any = true; }
    }
    if (any) from++;
  }
  refreshChests(player);
  return [got, from, full];
}
/** A green box around chests close by that hold something this layer needs. */
function showChests(player, s, b, st) {
  if (player.getDynamicProperty('bb:chestBox') === false) return;
  if (!st.chestAt || Date.now() - st.chestAt > 3000) {
    st.chestAt = Date.now();
    const want = new Set(needs(player, s, b, true).filter((r) => r.have < r.need).map((r) => r.id));
    st.chests = refreshChests(player).filter((o) => o.d === player.dimension.id && chestDist(player, o) <= RANGE && Object.keys(o.c).some((k) => want.has(k)));
  }
  for (const o of st.chests || []) for (const [x, z] of [[0, 0], [1, 0], [0, 1], [1, 1]]) for (const y of [0.05, 1.05]) particle(player, 'bb:ghost', { x: o.x + x, y: o.y + y, z: o.z + z }, GREEN);
}

// ---------------------------------------------------------------- the next block in your hand when a stack runs out
const slotOf = (player) => player.selectedSlotIndex ?? player.selectedSlot ?? 0;
const itemIds = new Map();   // build id -> Map(block name -> item)
function itemOfName(b, c) {
  let m = itemIds.get(b.id); if (!m) { m = new Map(); itemIds.set(b.id, m); }
  if (!m.has(c.name)) m.set(c.name, itemFor(c).id);
  return m.get(c.name);
}
function refillHand(player, s, b, st, next) {
  if (player.getDynamicProperty('bb:autoHand') === false) { st.hand = undefined; return; }
  let inv; try { inv = player.getComponent('minecraft:inventory').container; } catch { return; }
  const slot = slotOf(player), it = inv.getItem(slot), was = st.hand;
  st.hand = it ? { slot, id: it.typeId } : undefined;
  if (it || !was || was.slot !== slot || !st.ids || !st.ids.has(was.id)) return;   // only when a stack of this build's blocks just ran out
  const layer = b.layers[s.layer] || [], find = (id) => { for (let i = 0; i < inv.size; i++) { const x = inv.getItem(i); if (x && i !== slot && x.typeId === id) return i; } return -1; };
  let i = find(was.id);
  if (i < 0 && next) i = find(itemOfName(b, next));
  if (i < 0) for (const c of layer) { const wc = worldCell(s, b, c); let blk; try { blk = player.dimension.getBlock(wc); } catch {} if (!matches(blk, wc) && (i = find(itemOfName(b, wc))) >= 0) break; }
  if (i < 0) return;
  inv.swapItems(slot, i, inv); const now = inv.getItem(slot); st.hand = now ? { slot, id: now.typeId } : undefined;
}

// ---------------------------------------------------------------- auto-build (Creative)
const undo = new Map();   // player id -> [{x, y, z, perm}]

/** Places the cells (bottom first), then once more for any that fell off (a door's bottom half, a hanging lantern
 *  placed before the block it hangs from...). Returns how many were placed. Yields so the game keeps running. */
function* placeCells(dim, cells, before, keepChests) {
  let count = 0, n = 0;
  for (let pass = 0; pass < 2; pass++) {
    for (const wc of cells) {
      try {
        const blk = dim.getBlock(wc);
        if (!blk || matches(blk, wc)) continue;
        if (keepChests && blk.getComponent('minecraft:inventory')) continue;   // don't wipe out chests
        if (pass === 0 && before) before.push({ x: wc.x, y: wc.y, z: wc.z, perm: isGhost(blk) ? BlockPermutation.resolve('minecraft:air') : blk.permutation });
        let perm; try { perm = BlockPermutation.resolve(wc.name, wc.states); } catch { perm = BlockPermutation.resolve(wc.name); }
        blk.setPermutation(perm); if (pass === 0) count++;
      } catch {}
      if (++n % 150 === 0) yield;
    }
  }
  return count;
}
function autoBuild(player, s, b, onlyLayer) {
  if (!isCreative(player)) { player.sendMessage('§cAuto-build only works in Creative mode.'); return; }
  const dim = dimOf(player, s), before = [];
  const [lo, hi] = partLayers(b, s.part);
  const layers = onlyLayer ? [b.layers[s.layer] || []] : b.layers.slice(lo, hi + 1);
  s.auto = true; save(player);
  before.dim = dim;
  undo.set(player.id, before);
  const cells = [];
  for (const layer of layers) for (const c of layer) cells.push(worldCell(s, b, c));
  runJob((function* () {
    const count = yield* placeCells(dim, cells, before, true);
    player.sendMessage(`§aAuto-build finished: ${count} block${count === 1 ? '' : 's'} placed.§r Blueprint > Undo auto-build takes it back.`);
  })());
}
function undoAuto(player) {
  const list = undo.get(player.id);
  if (!list || !list.length) { player.sendMessage('Nothing to undo.'); return; }
  undo.delete(player.id);
  const dim = list.dim || player.dimension;
  runJob((function* () {
    let n = 0;
    for (const u of list.reverse()) { try { const blk = dim.getBlock(u); if (blk) blk.setPermutation(u.perm); } catch {} if (++n % 150 === 0) yield; }
    player.sendMessage('Undone.');
  })());
}

// ---------------------------------------------------------------- copying a build that stands in the world
const copying = new Map();   // player id -> { dim, a, b }: the two corners, picked with the Blueprint
const MAX_COPY = 64;         // the game's own limit for a structure, wide and deep
const boxOf = (c, b2) => { const b = c.b || b2 || c.a, lo = {}, hi = {}; for (const k of ['x', 'y', 'z']) { lo[k] = Math.min(c.a[k], b[k]); hi[k] = Math.max(c.a[k], b[k]); } return { lo, hi, w: hi.x - lo.x + 1, h: hi.y - lo.y + 1, d: hi.z - lo.z + 1 }; };
function lookedAt(player) {
  let h; try { h = player.getBlockFromViewDirection({ maxDistance: 60 }); } catch {}
  const l = h && h.block ? h.block.location || h.block : player.location;
  return { x: Math.floor(l.x), y: Math.floor(l.y), z: Math.floor(l.z) };
}
function startCopy(player) {
  if (!HAS_TYPE_NOW()) { player.sendMessage('§cCopying needs Minecraft 1.21 or newer.§r'); return; }
  const s = sessions.get(player.id); if (s) beforeChange(player, s);   // ghost blocks shouldn't be copied
  copying.set(player.id, { dim: player.dimension.id });
  player.sendMessage('§eCopy a build:§r look at one corner of it, at the bottom, and use the Blueprint. Then do the same at the opposite corner, at the top.');
}
/** The Blueprint while copying: first corner, second corner, then the page to save it. */
function copyCorner(player, c) {
  if (c.dim !== player.dimension.id) { copying.delete(player.id); player.sendMessage('Copying stopped: you went to another dimension.'); return; }
  if (!c.a) { c.a = lookedAt(player); sound(player, 'random.pop'); player.sendMessage('First corner set. Now the opposite corner: look at it and use the Blueprint.'); return; }
  if (!c.b) { c.b = lookedAt(player); sound(player, 'random.pop'); }
  copyMenu(player, c);
}
function copyTick(player, c) {
  if (c.dim !== player.dimension.id) return;
  if (!c.a) { const at = lookedAt(player); drawBox(player, { lo: at, hi: at, w: 1, h: 1, d: 1 }); bar(player, 'Copy a build  ·  look at the first corner and use the Blueprint'); return; }
  const q = boxOf(c, lookedAt(player)), big = q.w > MAX_COPY || q.d > MAX_COPY;
  drawBox(player, q);
  bar(player, `Copy a build  ·  ${big ? '§c' : '§e'}${q.w} x ${q.h} x ${q.d}§r` + (big ? `  ·  too wide (up to ${MAX_COPY})` : c.b ? '  ·  use the Blueprint to save it' : '  ·  look at the opposite corner and use the Blueprint'));
}
function drawBox(player, q) {
  const v = q.w > MAX_COPY || q.d > MAX_COPY ? RED : YELLOW, step = Math.max(1, Math.ceil((q.w + q.h + q.d) / 60));
  const x1 = q.hi.x + 1, y1 = q.hi.y + 1, z1 = q.hi.z + 1, dot = (x, y, z) => particle(player, 'bb:ghost', { x, y, z }, v);
  for (let i = q.lo.x; i <= x1; i += step) for (const y of [q.lo.y, y1]) for (const z of [q.lo.z, z1]) dot(i, y, z);
  for (let i = q.lo.y; i <= y1; i += step) for (const x of [q.lo.x, x1]) for (const z of [q.lo.z, z1]) dot(x, i, z);
  for (let i = q.lo.z; i <= z1; i += step) for (const x of [q.lo.x, x1]) for (const y of [q.lo.y, y1]) dot(x, y, i);
}
async function copyMenu(player, c) {
  const q = boxOf(c), big = q.w > MAX_COPY || q.d > MAX_COPY;
  const f = new ActionFormData().title('Copy a build').body(`${q.w} wide, ${q.h} high, ${q.d} deep.` + (big ? `\n§cToo big:§r a build can be up to ${MAX_COPY} wide and deep. Pick the corners again, or copy it in parts.` : '\nThe yellow box shows what gets copied.'));
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  const grow = (k, n) => { const top = c.a[k] > c.b[k] ? 'a' : 'b', low = top === 'a' ? 'b' : 'a', who = n > 0 ? top : low; c[who] = { ...c[who], [k]: c[who][k] + n }; return copyMenu(player, c); };
  if (!big) add('Save it', () => saveCopy(player, c));
  add('One higher', () => grow('y', 1));
  add('Five higher', () => grow('y', 5));
  add('One lower at the bottom', () => grow('y', -1));
  add('Pick the corners again', () => { c.a = c.b = undefined; player.sendMessage('Look at the first corner and use the Blueprint.'); });
  add('Stop copying', () => { copying.delete(player.id); });
  const r = await show(f, player);
  if (!r.canceled && r.selection !== undefined) await acts[r.selection]();
}
async function saveCopy(player, c) {
  const r = await show(textField(new ModalFormData().title('Save this build'), 'What do you want to call it?', 'My house', ''), player);
  if (r.canceled) return;
  const name = String(r.formValues[0] || '').replace(/§./g, '').trim().slice(0, 40) || 'My build', q = boxOf(c);
  const list = copies();
  if (Object.keys(list).length >= 150) { player.sendMessage('§cThis world has 150 copied builds already.§r Delete one first.'); return; }
  let slug = name.toLowerCase().replace(/[^a-z0-9]+/g, '_').replace(/^_+|_+$/g, '').slice(0, 30) || 'build', id = 'mybuilds:' + slug;
  for (let i = 2; list[id] || world.structureManager.get(id); i++) id = `mybuilds:${slug}_${i}`;
  try {
    world.structureManager.createFromWorld(id, player.dimension, q.lo, q.hi, { includeBlocks: true, includeEntities: false, saveMode: mc.StructureSaveMode ? mc.StructureSaveMode.World : 'World' });
  } catch (e) { player.sendMessage('§cCould not copy it.§r Stand closer, so the whole build is loaded, and try again.'); console.warn('[Build Blueprint] copy: ' + e); return; }
  copying.delete(player.id);
  list[id] = { name, by: player.name, of: player.id, size: [q.w, q.h, q.d] }; saveCopies();
  bar(player, 'Reading it...');
  loadBuild(id, (b) => {
    if (!b || !b.total) { try { world.structureManager.delete(id); } catch {} delete list[id]; saveCopies(); builds.delete(id); player.sendMessage('There was nothing in that box.'); return; }
    list[id].n = b.total; saveCopies(); sound(player, 'random.levelup');
    player.sendMessage(`§aSaved "${name}":§r ${b.total} blocks. Find it under Pick a build > Saved in this world.`);
    confirmBuild(player, id);
  });
}

// ---------------------------------------------------------------- how long you built, and what you finished
const clock = (sec) => { const m = Math.round(sec / 60), h = Math.floor(m / 60); return h ? `${h}h ${m % 60}m` : m ? `${m}m` : 'under a minute'; };
/** Counts building time: only while you're near the build and doing something (moved or looked around in the last 30 seconds). */
function countTime(player, s, b, st) {
  const l = player.location, r = player.getRotation(), key = `${l.x.toFixed(1)} ${l.z.toFixed(1)} ${Math.round(r.x)} ${Math.round(r.y)}`, t = system.currentTick;
  if (st.moveKey !== key) { st.moveKey = key; st.movedAt = t; }
  if (st.tickAt !== undefined && t - st.movedAt < 600 && !s.done) {
    const { w, d } = footprint(b, s.turns);
    if (l.x > s.ox - 16 && l.x < s.ox + w + 16 && l.z > s.oz - 16 && l.z < s.oz + d + 16) s.time = Math.round(((s.time || 0) + (t - st.tickAt) / 20) * 10) / 10;
  }
  st.tickAt = t;
}
/** "about 20m left", from your own speed so far (after two minutes, not with auto-build). */
function timeLeft(s, st) {
  if (s.auto || !s.time || s.time < 120 || !st || !st.all || st.placed < 20 || st.placed >= st.all) return '';
  return `, about ${clock((s.time / st.placed) * (st.all - st.placed))} left`;
}
async function finishedList(player) {
  const list = readList(player, 'bb:finished'), blocks = list.reduce((a, x) => a + (x.n || 0), 0), time = list.reduce((a, x) => a + (x.t || 0), 0);
  const lines = list.slice(0, 40).map((x) => `§e${x.name}§r  ${x.n} blocks` + (x.a ? ', with auto-build' : x.t ? `, ${clock(x.t)}` : ''));
  await show(new ActionFormData().title('What I built').body(`${list.length} build${list.length === 1 ? '' : 's'} finished, ${blocks} blocks` + (time ? `, ${clock(time)} of building` : '') + '.\n\n' + lines.join('\n')).button('OK'), player);
}

// ---------------------------------------------------------------- the menu
/** Shows a form; if the chat is still open (typed /bb:menu), waits until it closes. */
async function show(form, player) {
  for (let i = 0; i < 40; i++) {
    const r = await form.show(player);
    if (!FormCancelationReason || r.cancelationReason !== FormCancelationReason.UserBusy) return r;
    await new Promise((res) => system.runTimeout(res, 5));
  }
  return { canceled: true };
}
async function openMenu(player) {
  const s = sessions.get(player.id), b = s && buildOf(s);
  const f = new ActionFormData().title('Build Blueprint');
  const acts = [];
  const add = (text, fn) => { f.button(text); acts.push(fn); };
  const others = parked(player);
  if (others.length) add(`Builds here (${others.length + (s ? 1 : 0)})`, () => buildsHere(player));
  if (!s) {
    f.body(`Pick a build to make (${BUILDS.length} come with Build Blueprint). It shows up in front of you as markers, then you build it layer by layer.`);
    add('Pick a build', () => pickBuild(player));
    add('Copy a build from this world', () => startCopy(player));
    add('Build together with a friend', () => joinFriend(player));
    add('How it works', () => guide(player));
  } else if (!b) {
    f.body('Loading the build...');
    add('OK', () => {});
  } else {
    const st = live.get(player.id) || {};
    const pct = s.locked && st.all ? `, ${Math.floor((st.placed * 100) / st.all)}%% done` : '';   // %% shows as % in forms
    const where = s.locked ? `Building layer ${s.layer + 1} of ${b.sy}${pct}` + (s.time >= 60 ? `\nBuilt for ${clock(s.time)}${timeLeft(s, st)}` : '') : 'Not placed yet: move or turn it, then Place it';
    const co = s.part && s.part.n > 1 ? `\nTogether: you build part ${s.part.i + 1} of ${s.part.n} (layers ${partLayers(b, s.part)[0] + 1}-${partLayers(b, s.part)[1] + 1})` : '';
    const info = INFO.get(s.id);
    f.body(`§e${titleOf(s)}§r  (${b.sx} x ${b.sy} x ${b.sz}, ${b.total} blocks)${info && info.by ? '\nby ' + info.by : ''}\n${where}${co}`);
    if (!s.locked) {
      add('Place it (start building)', () => { s.locked = true; s.placed = true; s.done = false; s.layer = firstLayer(b, s); save(player); player.sendMessage('Placed! Build the layer the markers show; the next layer comes by itself.'); });
      add('Grab it (follows where you look)', () => grab(player, s));
      add('Move it...', () => moveMenu(player, s, b));
      add('Turn it', () => { moved(player, s); turnBuild(s, b); save(player); reopen(player); });
      add(s.flip ? 'Flip it back' : 'Flip it (mirror image)', () => { moved(player, s); s.flip = !s.flip; save(player); reopen(player); });
    } else {
      add('Blocks this layer needs', () => showNeeds(player, s, b, true));
      add('Gather run (whole build checklist)', () => gatherRun(player, s, b));
      add('Chests...', () => chestMenu(player, s, b));
      add('Layer up', () => { beforeChange(player, s); s.layer = Math.min(partLayers(b, s.part)[1], s.layer + 1); s.done = false; save(player); });
      add('Layer down', () => { beforeChange(player, s); s.layer = Math.max(partLayers(b, s.part)[0], s.layer - 1); s.done = false; save(player); });
      add('Layers and view...', () => layerMenu(player, s, b));
      if (isCreative(player)) add('Auto-build...', () => autoMenu(player, s, b));
    }
    add('Change this build...', () => changeMenu(player, s, b));
    add('Build together with a friend', () => joinFriend(player));
    add('Pick another build', () => pickBuild(player));
    add('Settings', () => settings(player));
    if (readList(player, 'bb:finished').length) add('What I built', () => finishedList(player));
    add('How it works', () => guide(player));
  }
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  const fn = acts[r.selection];
  if (fn) fn();
}
function reopen(player) { system.runTimeout(() => openMenu(player), 2); }

const GUIDE = [
  ['Start a build', 'Open the menu with the Blueprint' + (GHOSTS.size ? ' (or type /bb:menu)' : '') + ' and press §ePick a build§r.\n\nIt shows up in front of you as a yellow box. §eGrab it§r and it follows where you look: use the Blueprint to set it down, or sneak and use it to turn it.\n\nWhen it is where you want it, press §ePlace it§r.\n\nLost your Blueprint? Craft one from paper and blue dye.'],
  ['Build it', 'You build one layer at a time, from the bottom up. ' + (GHOSTS.size ? 'Small see-through blocks show' : 'Colored markers show') + ' where every block goes.\n\n§eYellow§r: the next block to place.\n§cRed§r: a wrong block, or one that got broken.\n\nThe line above your hotbar says what to place and where. When a layer is done, the next one comes by itself.'],
  ['Layers', '§eLayers and view§r has it all: see one layer, the next two as well, or the whole build at once.\n\nJump to the layer you stand on, to the first one with something missing, or to the nearest missing block.\n\n§eShow only one kind of block§r is handy to place all the logs first, for example.'],
  ['Swap blocks', 'Want it in spruce instead of oak? Press §eChange this build > Swap blocks§r.\n\nChange a whole wood, stone or color at once: planks, stairs, slabs, fences and doors all follow. Or change just one block, or leave it out.\n\nUndo and §ePut every block back§r are on the same page.'],
  ['Get the blocks', '§eBlocks this layer needs§r shows what you have and what is missing. Quick way: sneak and use the Blueprint.\n\n§eGather run§r is a checklist for the whole build, in stacks and shulker boxes.\n\nStill choosing? §eBlocks it needs§r shows the list before you start.'],
  ['More than one build', 'Pick another build any time: the one you placed waits for you under §eBuilds here§r, with its own spot, layer and progress.\n\n§eAnother copy§r puts the same build down again, for a row of houses. §eGive it a name§r helps you tell them apart.'],
  ['Chests', 'Open a chest or barrel once and the add-on remembers what is in it. Your lists then say how much is in your chests, and a green box marks the ones with blocks this layer needs.\n\nStand next to them and press §eChests > Take§r to get what you need in one go.'],
  ['Build with friends', 'One player picks a build and places it. The others press §eBuild together with a friend§r and join it.\n\nYou can split it by floors, so everyone gets their own part.'],
  ['Your own builds', 'Press §ePick a build > Copy one from this world§r, then use the Blueprint on two opposite corners of the build. Give it a name, and you can build it again anywhere in this world.\n\nBuilds saved with a structure block show up in the same list.\n\nWant yours in the add-on? Post it on our Discord: discord.gg/xD6zRFZ87P'],
];
async function guide(player) {
  const f = new ActionFormData().title('How it works').body('What do you want to know?');
  for (const [t] of GUIDE) f.button(t);
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  const [t, text] = GUIDE[r.selection];
  const q = await show(new ActionFormData().title(t).body(text).button('Back').button('Close'), player);
  if (!q.canceled && q.selection === 0) await guide(player);
}

const canUse = (id) => INFO.has(id) || !!world.structureManager.get(id);
async function pickBuild(player) {
  // 1. stars, the last ones, a category, search, or the world's own structures
  const cats = [...new Set(BUILDS.map((b) => b.cat))].sort();
  const mine = worldIds(), stars = readList(player, 'bb:stars').filter(canUse), last = readList(player, 'bb:recent').filter(canUse);
  const f = new ActionFormData().title('Pick a build').body(`${BUILDS.length} builds. Pick a group, or search by name.`);
  const acts = [];
  const add = (text, list) => { f.button(text); acts.push(list); };
  add('Search by name', () => search(player));
  if (stars.length) add(`Starred\n§8${stars.length} build${stars.length === 1 ? '' : 's'}`, () => pickFrom(player, stars, {}));
  if (last.length) add(`Used lately\n§8${last.length} build${last.length === 1 ? '' : 's'}`, () => pickFrom(player, last, { sort: 'as is' }));
  add('Surprise me\n§8a random build', () => confirmBuild(player, BUILDS[Math.floor(Math.random() * BUILDS.length)].id));
  add('Copy one from this world\n§8any build that stands here', () => startCopy(player));
  add(`Every build\n§8${BUILDS.length} builds`, () => pickFrom(player, BUILDS.map((b) => b.id), {}));
  if (mine.length) add(`Saved in this world\n§8${mine.length} structure${mine.length === 1 ? '' : 's'}`, () => pickFrom(player, mine, {}));
  for (const c of cats) add(`${c}\n§8${BUILDS.filter((b) => b.cat === c).length} builds`, () => pickFrom(player, BUILDS.filter((b) => b.cat === c).map((b) => b.id), {}));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  await acts[r.selection]();
}
async function search(player) {
  const q = await show(textField(new ModalFormData().title('Find a build'), 'Type part of a name (or a builder):', 'house, tower, ship...'), player);
  if (q.canceled) return;
  const words = String((q.formValues && q.formValues[0]) || '').toLowerCase().trim().split(/\s+/);
  const list = BUILDS.filter((b) => { const t = `${b.name} ${b.by || ''} ${b.cat}`.toLowerCase(); return words.every((w) => t.includes(w)); }).map((b) => b.id);
  if (!list.length) { player.sendMessage('No build matches "' + words.join(' ') + '".'); return; }
  await pickFrom(player, list, {});
}

const SIZES = [['any size', () => true], ['small (up to 500 blocks)', (n) => n <= 500], ['medium (500 to 3,000)', (n) => n > 500 && n <= 3000], ['big (over 3,000)', (n) => n > 3000]];
const SORTS = ['name', 'fewest blocks', 'most blocks'];
/** A page of builds (50 at a time), by size and in the order asked for. o: { page, size, sort } */
async function pickFrom(player, all, o) {
  const PER = 50, stars = new Set(readList(player, 'bb:stars'));
  const size = o.size || 0, sort = o.sort || SORTS[0], n = (id) => (INFO.get(id) || { n: 0 }).n;
  let list = size ? all.filter((id) => INFO.has(id) && SIZES[size][1](n(id))) : [...all];
  if (sort === 'name') list.sort((a, b) => niceName(a).localeCompare(niceName(b)));
  else if (sort !== 'as is') list.sort((a, b) => (sort === 'fewest blocks' ? n(a) - n(b) : n(b) - n(a)));
  const pages = Math.max(1, Math.ceil(list.length / PER)), page = Math.min(o.page || 0, pages - 1), part = list.slice(page * PER, page * PER + PER);
  const f = new ActionFormData().title(pages > 1 ? `Pick a build (page ${page + 1} of ${pages})` : 'Pick a build').body(list.length ? `${list.length} build${list.length === 1 ? '' : 's'}` : 'No build of this size here.');
  const acts = [];
  const add = (text, fn) => { f.button(text); acts.push(fn); };
  if (all.length > 5) {
    add(`Size: ${SIZES[size][0]}`, () => pickFrom(player, all, { ...o, size: (size + 1) % SIZES.length, page: 0 }));
    add(`Sort by: ${sort === 'as is' ? 'last used' : sort}`, () => pickFrom(player, all, { ...o, sort: SORTS[(SORTS.indexOf(sort) + 1) % SORTS.length], page: 0 }));
  }
  if (page > 0) add('< Back a page', () => pickFrom(player, all, { ...o, page: page - 1 }));
  for (const id of part) {
    const i = INFO.get(id);
    add((stars.has(id) ? '* ' : '') + niceName(id) + '\n§8' + (i ? `${i.size.join('x')} · ${i.n} blocks${i.by ? ' · ' + i.by : ''}` : id), () => confirmBuild(player, id, () => pickFrom(player, all, o)));
  }
  if (page < pages - 1) add('More >', () => pickFrom(player, all, { ...o, page: page + 1 }));
  add('Back', () => pickBuild(player));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  await acts[r.selection]();
}
async function confirmBuild(player, id, back) {
  const i = INFO.get(id), stars = readList(player, 'bb:stars'), on = stars.includes(id);
  const body = i ? `§e${i.name}§r\n${i.size.join(' x ')} (wide x high x deep), ${i.n} blocks\n${i.by ? 'by ' + i.by + '\n' : ''}${i.desc ? '\n' + i.desc + '\n' : ''}` : `§e${niceName(id)}§r\n${copies()[id] ? `${copies()[id].size.join(' x ')} (wide x high x deep), ${copies()[id].n || '?'} blocks\nCopied by ${copies()[id].by}\n` : 'Saved in this world\n'}`;
  const own = copies()[id], f = new ActionFormData().title('Build this?').body(body), acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  add('Put it in front of me', () => startBuild(player, id));
  add('Blocks it needs', async () => { const n = await blocksFirst(player, id); if (n) await confirmBuild(player, id, back); });
  add(on ? 'Take the star off' : 'Star it', () => { writeList(player, 'bb:stars', on ? stars.filter((x) => x !== id) : [id, ...stars].slice(0, 200)); return confirmBuild(player, id, back); });
  if (own && own.of === player.id) {
    add('Rename it', async () => {
      const q = await show(textField(new ModalFormData().title('Rename'), 'New name:', 'My house', own.name), player);
      const n = q.canceled ? '' : String(q.formValues[0] || '').replace(/§./g, '').trim().slice(0, 40);
      if (n) { own.name = n; saveCopies(); if (builds.has(id)) builds.get(id).name = n; labels.delete(id); }
      await confirmBuild(player, id, back);
    });
    add('Delete it...', async () => {
      const q = await show(new ActionFormData().title('Delete it?').body(`§e${own.name}§r goes off the list for good. The build in the world stays.`).button('Keep it').button('§cDelete it'), player);
      if (q.canceled || q.selection !== 1) { await confirmBuild(player, id, back); return; }
      try { world.structureManager.delete(id); } catch {}
      delete copies()[id]; saveCopies(); player.sendMessage(`"${own.name}" is deleted.`);
    });
  }
  add('Back', () => (back ? back() : pickBuild(player)));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  await acts[r.selection]();
}
/** What a build needs, before you start it: every block, what you carry, and how far that gets you. */
async function blocksFirst(player, id) {
  bar(player, 'Counting the blocks of ' + niceName(id) + '...');
  const b = await new Promise((res) => loadBuild(id, res));
  if (!b) { player.sendMessage('§cCould not read that build.'); return false; }
  const rows = needs(player, { id, ox: 0, oy: 0, oz: 0, turns: 0, locked: false, layer: 0 }, b, false);
  const all = rows.reduce((a, r) => a + r.need, 0), have = rows.reduce((a, r) => a + Math.min(r.need, r.have), 0);
  const r = await show(new ActionFormData().title(b.name).body(`You carry §e${all ? Math.floor((have * 100) / all) : 100}%%§r of what it needs.\n${carry(rows, new Set())}\n\nhave / need\n` + needLines(rows)).button('Back').button('Close'), player);
  return !r.canceled && r.selection === 0;
}
function startBuild(player, id, more) {
  bar(player, 'Loading ' + niceName(id) + '...');
  loadBuild(id, (b) => {
    if (!b) { player.sendMessage('§cCould not read that build.'); return; }
    if (!park(player)) return;
    const s = { id, ox: 0, oy: 0, oz: 0, turns: 0, locked: false, layer: 0, ...(more || {}) };
    placeInFront(player, s, b);
    sessions.set(player.id, s); save(player);
    writeList(player, 'bb:recent', [id, ...readList(player, 'bb:recent').filter((x) => x !== id)].slice(0, 15));
    player.sendMessage(`§e${b.name}§r is in front of you (the yellow box). Use the Blueprint to grab, move, turn or flip it, then Place it.`);
  });
}

async function autoMenu(player, s, b) {
  const f = new ActionFormData().title('Auto-build').body('Creative only: the add-on places the blocks for you. Chests that are already there are left alone.');
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  add('Auto-build this layer', () => autoBuild(player, s, b, true));
  add('Auto-build everything', () => autoBuild(player, s, b, false));
  if ((undo.get(player.id) || []).length) add('Undo auto-build', () => undoAuto(player));
  add('Back', () => reopen(player));
  const r = await show(f, player);
  if (!r.canceled && r.selection !== undefined) await acts[r.selection]();
}
/** Things you do once in a while with a build. */
async function changeMenu(player, s, b) {
  const f = new ActionFormData().title('Change this build').body(`§e${titleOf(s)}§r`);
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  add('Swap blocks...', () => swapMenu(player, s));
  if (s.locked) add('Move it again', () => { beforeChange(player, s); s.locked = false; save(player); reopen(player); });
  if (s.placed) add('Another copy of this one', () => startBuild(player, s.id, { flip: s.flip, label: s.label, swaps: s.swaps }));
  add('Give it a name', () => nameBuild(player, s));
  add('Remove this build', () => { beforeChange(player, s); grabs.delete(player.id); sessions.delete(player.id); save(player); player.sendMessage('Build removed. The blocks you placed stay. Pick one again any time.'); });
  add('Back', () => reopen(player));
  const r = await show(f, player);
  if (!r.canceled && r.selection !== undefined) await acts[r.selection]();
}

// ---- swapping blocks
const swapLog = new Map();   // player id -> { of: session, list: [earlier swaps] }
/** change: { block it is now: block to use instead ('' = leave it out) }. Says how many blocks changed. */
function applySwap(player, s, change, stayed) {
  const plain = builds.get(s.id), before = s.swaps || {};
  if (!plain) return;
  const names = new Map(); for (const l of plain.layers) for (const c of l) names.set(c.name, (names.get(c.name) || 0) + 1);
  const swaps = { ...before }; let n = 0;
  for (const [orig, count] of names) {
    const now = before[orig] ?? orig;
    if (now === '' || !(now in change) || change[now] === now) continue;
    if (change[now] === orig) delete swaps[orig]; else swaps[orig] = change[now];
    n += count;
  }
  if (!n) { player.sendMessage('Nothing to change.'); return; }
  beforeChange(player, s);
  let log = swapLog.get(player.id); if (!log || log.of !== s) { log = { of: s, list: [] }; swapLog.set(player.id, log); }
  log.list.push(before); s.swaps = Object.keys(swaps).length ? swaps : undefined; s.only = undefined; s.done = false; save(player);
  player.sendMessage(`§aChanged ${n} block${n === 1 ? '' : 's'} of the build.§r` + (stayed ? ` ${stayed} kind${stayed === 1 ? '' : 's'} of block stayed as ${stayed === 1 ? 'it was' : 'they were'} (no match).` : ''));
}
function kindsOf(b) { const m = new Map(); for (const l of b.layers) for (const c of l) m.set(c.name, (m.get(c.name) || 0) + 1); return m; }
async function swapMenu(player, s) {
  const b = buildOf(s); if (!b) return;
  const kinds = kindsOf(b), groups = { wood: new Map(), stone: new Map(), color: new Map() };
  for (const [n, k] of kinds) { const g = familyOf(n); if (g) groups[g.kind].set(g.of, (groups[g.kind].get(g.of) || 0) + k); }
  const log = swapLog.get(player.id), f = new ActionFormData().title('Swap blocks').body('Use other blocks than the build does. Blocks you already placed stay, and count as wrong if the build now wants something else.');
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  if (groups.wood.size) add('Change a wood\n§8planks, logs, stairs, doors: all of it', () => swapFamily(player, s, kinds, groups.wood, 'wood', WOODS));
  if (groups.stone.size) add('Change a stone\n§8blocks, stairs, slabs and walls', () => swapFamily(player, s, kinds, groups.stone, 'stone', Object.keys(STONES)));
  if (groups.color.size) add('Change a color\n§8wool, concrete, glass, carpet...', () => swapFamily(player, s, kinds, groups.color, 'color', COLORS));
  add('Change one block', () => swapOne(player, s, kinds));
  if (log && log.of === s && log.list.length) add('Undo the last swap', () => { beforeChange(player, s); s.swaps = log.list.pop(); if (s.swaps && !Object.keys(s.swaps).length) s.swaps = undefined; s.done = false; save(player); return swapMenu(player, s); });
  if (s.swaps) add('Put every block back', () => { const l = log && log.of === s ? log : { of: s, list: [] }; l.list.push(s.swaps); swapLog.set(player.id, l); beforeChange(player, s); s.swaps = undefined; s.done = false; save(player); player.sendMessage('The build has its own blocks again.'); });
  add('Back', () => changeMenu(player, s, b));
  const r = await show(f, player);
  if (!r.canceled && r.selection !== undefined) await acts[r.selection]();
}
const nice = (n) => niceName(String(n));
async function swapFamily(player, s, kinds, have, kind, all) {
  const from = [...have].sort((a, b) => b[1] - a[1]);
  let pick = from.length === 1 ? [from[0][0]] : null;
  if (!pick) {
    const f = new ActionFormData().title('Change which one?').body('');
    f.button(`All of them\n§8${from.map((x) => nice(x[0])).join(', ').slice(0, 60)}`);
    for (const [n, k] of from) f.button(`${nice(n)}\n§8${k} blocks`);
    const r = await show(f, player);
    if (r.canceled || r.selection === undefined) return;
    pick = r.selection === 0 ? from.map((x) => x[0]) : [from[r.selection - 1][0]];
  }
  const mine = [...kinds.keys()].filter((n) => { const g = familyOf(n); return g && g.kind === kind && pick.includes(g.of); });
  const to = all.filter((o) => !(pick.length === 1 && pick[0] === o)).map((o) => [o, mine.filter((n) => sameIn(n, o, blockExists)).length]).filter(([, k]) => k > 0);
  if (!to.length) { player.sendMessage('This version of Minecraft has nothing to swap it with.'); return; }
  const f = new ActionFormData().title('Change it to').body(pick.map(nice).join(', ') + ' becomes:');
  for (const [o, k] of to) f.button(nice(o) + (k < mine.length ? `\n§8${mine.length - k} kind${mine.length - k === 1 ? '' : 's'} of block stay` : ''));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  const change = {}, o = to[r.selection][0]; let stayed = 0;
  for (const n of mine) { const x = sameIn(n, o, blockExists); if (x) change[n] = x; else stayed++; }
  applySwap(player, s, change, stayed);
}
async function swapOne(player, s, kinds) {
  const list = [...kinds].sort((a, b) => b[1] - a[1]).slice(0, 100), f = new ActionFormData().title('Change which block?').body('');
  for (const [n, k] of list) f.button(`${label(n)}\n§8${k} in the build`);
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  const name = list[r.selection][0], alike = similar(name, blockExists);
  let hand; try { const it = player.getComponent('minecraft:inventory').container.getItem(slotOf(player)); if (it && blockExists(it.typeId) && it.typeId !== name && !it.typeId.startsWith('bb:')) hand = it.typeId; } catch {}
  const g = new ActionFormData().title(label(name)).body('Use this instead:'), acts = [], add = (text, fn) => { g.button(text); acts.push(fn); };
  add('Type a name...', () => swapSearch(player, s, name));
  if (hand) add(`${label(hand)}\n§8the block in your hand`, () => applySwap(player, s, { [name]: hand }));
  add('Leave it out of the build', () => applySwap(player, s, { [name]: '' }));
  for (const n of alike) add(label(n), () => applySwap(player, s, { [name]: n }));
  const q = await show(g, player);
  if (!q.canceled && q.selection !== undefined) await acts[q.selection]();
}
let allNames;
function blockNames() {
  if (!allNames) {
    try { allNames = mc.BlockTypes.getAll().map((t) => t.id); } catch { allNames = [...GHOSTS].map((n) => 'minecraft:' + n); }
    allNames = allNames.filter((n) => !n.startsWith('bb:') && !SKIP.has(n) && !/^minecraft:(element_|hard_|light_block|flowing_|unknown|info_update|reserved6|client_request|barrier|border_block|allow|deny|(moving_block)|invisible_bedrock|camera|chemical|underwater_t|colored_torch|.*command_block|jigsaw|structure_block|end_portal$|end_gateway|portal$|fire$|soul_fire)/.test(n)).sort();
  }
  return allNames;
}
async function swapSearch(player, s, name) {
  const q = await show(textField(new ModalFormData().title('Swap ' + label(name)), 'Type part of a block name:', 'brick, copper, leaves...'), player);
  if (q.canceled) return;
  const words = String(q.formValues[0] || '').toLowerCase().trim().split(/[\s_]+/).filter(Boolean);
  const hits = words.length ? blockNames().filter((n) => n !== name && words.every((w) => n.includes(w)) && blockExists(n)).sort((a, b) => a.length - b.length).slice(0, 60) : [];
  if (!hits.length) { player.sendMessage('No block with that name.'); return; }
  const f = new ActionFormData().title('Pick a block').body(`${label(name)} becomes:`);
  for (const n of hits) f.button(label(n));
  const r = await show(f, player);
  if (!r.canceled && r.selection !== undefined) applySwap(player, s, { [name]: hits[r.selection] });
}
async function nameBuild(player, s) {
  const r = await show(textField(new ModalFormData().title('Name this build'), 'Name (empty = its own name):', 'Our house', s.label || ''), player);
  if (r.canceled) return;
  s.label = String(r.formValues[0] || '').replace(/§./g, '').trim().slice(0, 40) || undefined; save(player); reopen(player);
}
/** Every build you have in this world: which one, where, how far along. */
async function buildsHere(player) {
  const cur = sessions.get(player.id), list = parked(player);
  const line = (s) => {
    const where = s.dim && s.dim !== player.dimension.id ? `in ${DIM_NAMES[s.dim] || 'another dimension'}` : `${Math.round(Math.hypot(s.ox - player.location.x, s.oz - player.location.z))} blocks away`;
    return `${titleOf(s)}\n§8${s.done ? 'done' : s.locked || s.placed ? `${s.pct || 0}%% done` : 'not placed yet'} · ${where}`;
  };
  const f = new ActionFormData().title('Builds here').body('Pick the one you want to go on with. The others keep their spot and their progress.');
  if (cur) f.button('§2You are on: §r' + line(cur));
  for (const s of list) f.button(line(s));
  f.button('Back');
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  const i = r.selection - (cur ? 1 : 0);
  if (i < 0 || i >= list.length) { reopen(player); return; }
  const s = list[i];
  const q = await show(new ActionFormData().title(titleOf(s)).body(`${line(s)}\n§rIts corner is at ${s.ox}, ${s.oy}, ${s.oz}.`).button('Go on with this one').button('Give it a name').button('Take it off the list').button('Back'), player);
  if (q.canceled) return;
  if (q.selection === 0) switchTo(player, i);
  else if (q.selection === 1) {
    const n = await show(textField(new ModalFormData().title('Name this build'), 'Name (empty = its own name):', 'Our house', s.label || ''), player);
    if (!n.canceled) { s.label = String(n.formValues[0] || '').replace(/§./g, '').trim().slice(0, 40) || undefined; writeList(player, 'bb:parked', list); }
    await buildsHere(player);
  } else if (q.selection === 2) { list.splice(i, 1); writeList(player, 'bb:parked', list); player.sendMessage(`${titleOf(s)} is off the list. The blocks you placed stay.`); if (list.length) await buildsHere(player); }
  else await buildsHere(player);
}

/** Moving a build: by blocks, to exact coordinates, onto the ground, and undo. */
async function moveMenu(player, s, b) {
  const m = moves.get(player.id), f = new ActionFormData().title('Move the build').body(`Its corner is at §e${s.ox}, ${s.oy}, ${s.oz}§r (the lowest x, y and z).`);
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  const again = () => { save(player); system.runTimeout(() => moveMenu(player, s, b), 2); };
  add('Up 1', () => { moved(player, s); s.oy++; again(); });
  add('Down 1', () => { moved(player, s); s.oy--; again(); });
  add('Onto the ground', () => { moved(player, s); s.oy = toGround(player, s, b); again(); });
  add('In front of me', () => { moved(player, s); placeInFront(player, s, b); save(player); });
  add('By a number of blocks', async () => {
    const f2 = new ModalFormData().title('Move by');
    textField(f2, 'Forward (the way you look, -5 = back):', '0', '0'); textField(f2, 'Right (-5 = left):', '0', '0'); textField(f2, 'Up (-5 = down):', '0', '0');
    const r = await show(f2, player);
    if (r.canceled) return;
    const [fw, rt, up] = r.formValues.map((v) => parseInt(String(v), 10) || 0);
    const face = Math.round((((player.getRotation().y % 360) + 360) % 360) / 90) % 4, F = [[0, 1], [-1, 0], [0, -1], [1, 0]][face], R = [[-1, 0], [0, -1], [1, 0], [0, 1]][face];
    moved(player, s); s.ox += fw * F[0] + rt * R[0]; s.oz += fw * F[1] + rt * R[1]; s.oy += up; save(player);
  });
  add('To exact coordinates', async () => {
    const f2 = new ModalFormData().title('Move to');
    textField(f2, 'X:', '0', String(s.ox)); textField(f2, 'Y (the bottom layer):', '64', String(s.oy)); textField(f2, 'Z:', '0', String(s.oz));
    const r = await show(f2, player);
    if (r.canceled) return;
    const v = r.formValues.map((t) => Number(String(t).trim() === '' ? NaN : t));
    if (!v.every((n) => Number.isFinite(n) && Math.abs(n) < 3e7)) { player.sendMessage('§cType three numbers, like 100, 64 and -20.'); return; }
    moved(player, s); s.dim = player.dimension.id; [s.ox, s.oy, s.oz] = v.map(Math.floor); save(player);
    player.sendMessage(`Moved to ${s.ox}, ${s.oy}, ${s.oz}.`);
  });
  if (m && m.of === s.id && m.back.length) add('Undo the last move', () => { undoMove(player, s, false); again(); });
  if (m && m.of === s.id && m.fwd.length) add('Redo', () => { undoMove(player, s, true); again(); });
  add('Back', () => reopen(player));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  await acts[r.selection]();
}

/** Everything about layers: which ones show, jumping to one, finding what's missing, and showing just one kind of block. */
async function layerMenu(player, s, b) {
  const [lo, hi] = partLayers(b, s.part), v = viewOf(player), names = Object.keys(VIEWS);
  const f = new ActionFormData().title('Layers and view').body(`You are on layer §e${s.layer + 1}§r of ${b.sy}.` + (s.only ? `\nShowing only §e${label(s.only)}§r.` : ''));
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  const go = (y) => { beforeChange(player, s); s.layer = Math.max(lo, Math.min(hi, y)); s.done = false; save(player); };
  add(`Show: ${VIEWS[v]}`, () => { beforeChange(player, s); player.setDynamicProperty('bb:view', names[(names.indexOf(v) + 1) % names.length]); return layerMenu(player, s, b); });
  add('The layer I stand on', () => { const y = Math.floor(player.location.y + 0.01) - s.oy; go(y); player.sendMessage(`Layer ${s.layer + 1}.` + (y < lo || y > hi ? ' You are ' + (y < lo ? 'below' : 'above') + ' the build.' : '')); });
  add('Go to layer...', () => goToLayer(player, s, b));
  add('First layer with something missing', () => findMissing(player, s, b, true));
  add('Nearest missing block', () => findMissing(player, s, b, false));
  add(s.only ? 'Show every block again' : 'Show only one kind of block...', async () => {
    if (s.only) { beforeChange(player, s); s.only = undefined; save(player); return; }
    const kinds = new Map();
    for (const c of b.layers[s.layer] || []) { let blk; const wc = worldCell(s, b, c); try { blk = dimOf(player, s).getBlock(wc); } catch {} if (!matches(blk, wc)) kinds.set(c.name, (kinds.get(c.name) || 0) + 1); }
    const list = [...kinds].sort((x, y) => y[1] - x[1]).slice(0, 80);
    const f2 = new ActionFormData().title('Show only...').body('Pick a block: just the spots for that one show on this layer, until they are all placed.');
    for (const [n, k] of list) f2.button(`${label(n)}\n§8${k} left`);
    const r = await show(f2, player);
    if (r.canceled || r.selection === undefined) return;
    beforeChange(player, s); s.only = list[r.selection][0]; save(player);
  });
  add('Back', () => reopen(player));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  await acts[r.selection]();
}
/** Looks through the whole build (your part) for blocks that aren't there yet, and goes to that layer. */
function findMissing(player, s, b, lowest) {
  const [lo, hi] = partLayers(b, s.part), dim = dimOf(player, s), l = player.location;
  bar(player, 'Looking...');
  runJob((function* () {
    let best = null, bestD = Infinity, n = 0, far = 0;
    for (let y = lo; y <= hi && !(lowest && best); y++) for (const c of b.layers[y] || []) {
      const wc = worldCell(s, b, c); let blk; try { blk = dim.getBlock(wc); } catch {}
      if (++n % 400 === 0) yield;
      if (!blk) { far++; continue; }   // too far away to see
      if (matches(blk, wc)) continue;
      const d = (wc.x + 0.5 - l.x) ** 2 + (wc.y - l.y) ** 2 + (wc.z + 0.5 - l.z) ** 2;
      if (d < bestD) { bestD = d; best = wc; }
    }
    if (sessions.get(player.id) !== s) return;
    if (!best) { player.sendMessage(far ? 'Nothing missing in the part you can see. Go closer to the rest of the build and look again.' : '§aNothing is missing, it is all there!'); return; }
    beforeChange(player, s); s.layer = best.y - s.oy; s.done = false; s.only = undefined; save(player);
    player.sendMessage(`Layer ${s.layer + 1}: §e${label(best.name)}§r goes at ${best.x}, ${best.y}, ${best.z} (${dirWords(player, best.x, best.y, best.z)}).`);
  })());
}
/** Chests you opened: take what the build needs, or see where a block is. */
async function chestMenu(player, s, b) {
  const list = refreshChests(player), here = list.filter((o) => o.d === player.dimension.id && chestDist(player, o) <= REACH);
  const f = new ActionFormData().title('Chests').body(list.length
    ? `The add-on knows ${list.length} chest${list.length === 1 ? '' : 's'}, ${here.length} within ${REACH} blocks of you.\n\nTake moves blocks your build still needs into your inventory.`
    : 'Open a chest or barrel once, and the add-on remembers what is in it. Then your lists say what is in your chests, and you can take what you need from here.');
  const acts = [], add = (text, fn) => { f.button(text); acts.push(fn); };
  const take = (layer) => { const [n, k, full] = takeFrom(player, s, b, layer); if (n) sound(player, 'random.pop'); player.sendMessage(n ? `§aTook ${n} block${n === 1 ? '' : 's'} from ${k} chest${k === 1 ? '' : 's'}.§r` + (full ? ' Your inventory is full.' : '') : full ? 'Your inventory is full.' : 'Nothing in the chests here that you still need.'); };
  if (here.length) { add('Take what this layer needs', () => take(true)); add('Take what the whole build needs', () => take(false)); }
  if (list.length) {
    add('Where is...', async () => {
      const rows = needs(player, s, b, false).filter((r) => r.chest);
      if (!rows.length) { player.sendMessage('None of the blocks you still need are in your chests.'); return; }
      const near = (id) => list.filter((o) => o.c[id]).sort((x, y) => (x.d === player.dimension.id ? chestDist(player, x) : 1e9) - (y.d === player.dimension.id ? chestDist(player, y) : 1e9))[0];
      const text = rows.slice(0, 60).map((r) => { const o = near(r.id); return `§e${label(r.id)}§r: ${r.chest} in chests, nearest ${o.x}, ${o.y}, ${o.z}` + (o.d === player.dimension.id ? ` §8(${dirWords(player, o.x, o.y, o.z)})` : ` §8(${DIM_NAMES[o.d] || 'another dimension'})`) + '§r'; });
      const r = await show(new ActionFormData().title('Where is...').body(text.join('\n')).button('Back').button('Close'), player);
      if (!r.canceled && r.selection === 0) await chestMenu(player, s, b);
    });
    add('Forget all chests', () => { writeChests(player, []); player.sendMessage('All chests forgotten. Open one again and it is back.'); });
  }
  add('Back', () => reopen(player));
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  await acts[r.selection]();
}
/** The switches, all on one page. */
async function settings(player) {
  const on = (k) => player.getDynamicProperty(k) !== false, f = new ModalFormData().title('Settings'), keys = [];
  const sw = (k, text) => { toggle(f, text, on(k)); keys.push(k); };
  if (GHOSTS.size) sw('bb:ghosts', 'Ghost blocks (off = colored markers)');
  sw('bb:brokenWarn', 'Tell me when a finished block breaks');
  sw('bb:hint', 'The line above the hotbar (what to place next)');
  sw('bb:autoHand', 'Next block in my hand when a stack runs out');
  sw('bb:chestBox', 'Green box on chests with blocks I need');
  sw('bb:sounds', 'Sounds');
  const dist = [16, 32, 48], at = Math.max(0, dist.indexOf(rangeOf(player)));
  if (V2) f.dropdown('How far markers show', dist.map((d) => d + ' blocks'), { defaultValueIndex: at }); else f.dropdown('How far markers show', dist.map((d) => d + ' blocks'), at);
  const r = await show(f, player);
  if (r.canceled || !r.formValues) return;
  const s = sessions.get(player.id); if (s) beforeChange(player, s);
  keys.forEach((k, i) => player.setDynamicProperty(k, !!r.formValues[i]));
  player.setDynamicProperty('bb:range', dist[r.formValues[keys.length]] || RANGE);
}

async function goToLayer(player, s, b) {
  const [lo, hi] = partLayers(b, s.part);
  const r = await show(textField(new ModalFormData().title('Go to layer'), `Layer (${lo + 1}-${hi + 1}):`, String(s.layer + 1)), player);
  if (r.canceled) return;
  const n = parseInt(String((r.formValues && r.formValues[0]) || ''), 10);
  if (!(n >= lo + 1 && n <= hi + 1)) { player.sendMessage(`Pick a layer from ${lo + 1} to ${hi + 1}.`); return; }
  beforeChange(player, s); s.layer = n - 1; s.done = false; save(player);
}

const needLines = (rows) => rows.map((r) => `${r.have >= r.need ? '§a' : '§c'}${label(r.id)}§r  ${r.have}/${stacks(r.need, r.max)}${r.chest && r.have < r.need ? ` §2(+${r.chest} in chests)§r` : ''}`).join('\n');
async function showNeeds(player, s, b, onlyLayer) {
  refreshChests(player);
  const rows = needs(player, s, b, onlyLayer);
  await show(new ActionFormData().title(onlyLayer ? `Layer ${s.layer + 1} needs` : 'The whole build needs').body('have / need\n\n' + (rows.length ? needLines(rows) : '§aNothing left - you have placed it all!')).button('OK'), player);
}

/** The whole build's shopping list as a checklist: tick what's packed; the top line says how much there is to carry. */
async function gatherRun(player, s, b) {
  const rows = needs(player, s, b, false);
  if (!rows.length) { player.sendMessage('§aNothing left to gather - you have placed it all!'); return; }
  let packed;
  try { packed = new Set(JSON.parse(String(player.getDynamicProperty('bb:packed') || '[]'))); } catch { packed = new Set(); }
  const shown = rows.slice(0, 60);
  const f = new ModalFormData().title('Gather run');
  for (const r of shown) {
    const text = `${label(r.id)}: ${stacks(Math.max(0, r.need - r.have), r.max)}` + (r.have ? ` §8(have ${r.have})` : '') + (r.chest ? ` §2(${r.chest} in chests)` : '');
    toggle(f, text, packed.has(r.id));
  }
  player.sendMessage('§e' + carry(rows, packed) + '§r - tick what you have packed.');
  const r = await show(f, player);
  if (r.canceled || !r.formValues) return;
  shown.forEach((row, i) => { if (r.formValues[i]) packed.add(row.id); else packed.delete(row.id); });
  try { player.setDynamicProperty('bb:packed', JSON.stringify([...packed])); } catch {}
  player.sendMessage('§e' + carry(rows, packed));
}

/** Build together: copy a friend's build (same spot), and split it by floors so each of you builds part of it. */
async function joinFriend(player) {
  const others = world.getAllPlayers().filter((p) => p.id !== player.id && sessions.get(p.id));
  if (!others.length) {
    await show(new ActionFormData().title('Build together').body('Nobody else here has a build yet. One player picks a build and places it, then the others use "Build together" to join it.').button('OK'), player);
    return;
  }
  const f = new ActionFormData().title('Build together').body('Join a friend\'s build: you get the same build in the same spot.');
  for (const p of others) f.button(`${p.name}\n§8${niceName(sessions.get(p.id).id)}`);
  const r = await show(f, player);
  if (r.canceled || r.selection === undefined) return;
  const friend = others[r.selection], fs = sessions.get(friend.id);
  if (!fs) return;
  const parts = await show(textField(new ModalFormData().title('Split the work?'), 'How many builders? (1 = everyone builds everything; 2 or more = split by floors)', '2', '1'), player);
  if (parts.canceled) return;
  const n = Math.max(1, Math.min(8, parseInt(String((parts.formValues && parts.formValues[0]) || '1'), 10) || 1));
  let mineI = 0;
  if (n > 1) {
    const pick = new ActionFormData().title('Which part is yours?').body('Part 1 is the bottom floors, the last part the top.');
    for (let i = 0; i < n; i++) pick.button(`Part ${i + 1} of ${n}`);
    const pr = await show(pick, player);
    if (pr.canceled || pr.selection === undefined) return;
    mineI = pr.selection;
    if (!fs.part || fs.part.n !== n) { fs.part = { i: mineI === 0 ? 1 : 0, n }; save(friend); friend.sendMessage(`§e${player.name}§r joined your build. You build part ${fs.part.i + 1} of ${n}.`); }
  }
  loadBuild(fs.id, () => {
    const b = buildOf(fs);
    if (!b) return;
    if (!park(player)) return;
    const s = { id: fs.id, dim: fs.dim || friend.dimension.id, ox: fs.ox, oy: fs.oy, oz: fs.oz, turns: fs.turns, flip: fs.flip, swaps: fs.swaps, locked: true, placed: true, done: false, part: n > 1 ? { i: mineI, n } : undefined, layer: 0 };
    s.layer = firstLayer(b, s);
    sessions.set(player.id, s); save(player);
    player.sendMessage(`You joined §e${friend.name}§r's build` + (n > 1 ? ` - you build part ${mineI + 1} of ${n} (layers ${partLayers(b, s.part)[0] + 1}-${partLayers(b, s.part)[1] + 1}).` : '.'));
  });
}

// ---------------------------------------------------------------- ways in: the Blueprint item, /bb:menu
/** The Blueprint: sets a grabbed build down (sneaking: turns it), otherwise opens the menu (sneaking: what this layer needs). */
function useBlueprint(player) {
  const c = copying.get(player.id);
  if (c) { copyCorner(player, c); return; }
  const s = sessions.get(player.id), b = s && buildOf(s), g = grabs.get(player.id);
  if (g && s && b) {
    if (system.currentTick - g.since < 5) return;   // the same click that grabbed it
    if (player.isSneaking) { turnBuild(s, b); return; }
    grabs.delete(player.id); followLook(player, s, b); save(player); sound(player, 'random.pop');
    openMenu(player);
    return;
  }
  if (b && s.locked && player.isSneaking) { showNeeds(player, s, b, true); return; }
  openMenu(player);
}
world.afterEvents.itemUse.subscribe((e) => { if (e.itemStack && e.itemStack.typeId === 'bb:blueprint') useBlueprint(e.source); });
try {   // custom commands: Bedrock 1.21.100+ (script API 2.1)
  if (system.beforeEvents && system.beforeEvents.startup && mc.CommandPermissionLevel) {
    system.beforeEvents.startup.subscribe((init) => {
      init.customCommandRegistry.registerCommand(
        { name: 'bb:menu', description: 'Open the Build Blueprint menu', permissionLevel: mc.CommandPermissionLevel.Any, cheatsRequired: false },
        (origin) => { const p = origin.sourceEntity; if (p && p.typeId === 'minecraft:player') system.run(() => openMenu(p)); return { status: mc.CustomCommandStatus.Success }; });
    });
  }
} catch {}
try {   // when someone leaves, their ghost blocks go too (they come back with them)
  world.afterEvents.playerLeave.subscribe((e) => {
    const s = sessions.get(e.playerId), b = s && buildOf(s);
    if (b && s.dim && s.gl !== undefined) { try { clearGhosts(world.getDimension(s.dim), { ...s }, b, s.gl); } catch {} s.gl = undefined; }
    sessions.delete(e.playerId); live.delete(e.playerId); undo.delete(e.playerId); swapLog.delete(e.playerId); copying.delete(e.playerId); grabs.delete(e.playerId); moves.delete(e.playerId);
  });
} catch {}
// chests you open are remembered. Older versions don't tell when a block is used: there it's the chest you look at up close
const usedEvent = world.afterEvents.playerInteractWithBlock;
if (usedEvent && usedEvent.subscribe) {
  usedEvent.subscribe((e) => { const p = e.player, blk = e.block; if (p && blk && boxAt(blk.dimension, blk)) system.runTimeout(() => { try { rememberChest(p, blk); } catch {} }, 2); });
} else {
  system.runInterval(() => { for (const p of world.getAllPlayers()) { if (!sessions.has(p.id)) continue; try { const h = p.getBlockFromViewDirection({ maxDistance: 4 }); if (h && h.block && !chestsOf(p).some((o) => o.d === p.dimension.id && o.x === h.block.x && o.y === h.block.y && o.z === h.block.z)) rememberChest(p, h.block); } catch {} } }, 20);
}
world.afterEvents.playerSpawn.subscribe((e) => {
  const p = e.player;
  restore(p);
  if (e.initialSpawn && !p.getDynamicProperty('bb:gotItem')) {   // a Blueprint for everyone, once
    try { p.getComponent('minecraft:inventory').container.addItem(new ItemStack('bb:blueprint', 1)); p.setDynamicProperty('bb:gotItem', true); } catch {}
    p.sendMessage('§eBuild Blueprint:§r use the §eBlueprint§r item' + (GHOSTS.size ? ' (or type /bb:menu)' : '') + ' to pick a build.');
  }
});

// ---------------------------------------------------------------- self test (only from the server console: scriptevent bb:selftest)
system.afterEvents.scriptEventReceive.subscribe((e) => {
  if (e.id !== 'bb:selftest') return;
  const dim = world.getDimension('overworld');
  console.warn('BBTEST builds ' + BUILDS.length + ', runJob ' + (typeof system.runJob === 'function') + ', ghosts ' + GHOSTS.size + ', commands ' + !!(system.beforeEvents && system.beforeEvents.startup));
  if (GHOSTS.size) {   // every ghost block exists and can be put in the world
    let ok = 0; const bad = [];
    for (const g of GHOSTS) { try { BlockPermutation.resolve('bb:g_' + g); ok++; } catch (err) { if (bad.length < 8) bad.push(g); } }
    try { const blk = dim.getBlock({ x: 0, y: 150, z: 0 }); blk.setPermutation(ghostFor('minecraft:oak_planks')); console.warn('BBTEST ghost in world: ' + blockName(blk)); blk.setPermutation(BlockPermutation.resolve('minecraft:air')); } catch (err) { console.warn('BBTEST ghost in world FAIL ' + err); }
    console.warn(`BBTEST ghosts ${ok}/${GHOSTS.size}` + (bad.length ? ' FAIL ' + bad.join(', ') : ''));
  }
  // every build: the structure is there and its blocks are ones this game knows
  runJob((function* () {
    let ok = 0, missing = 0, unknown = 0, cells = 0, n = 0;
    const bad = [];
    const fast = HAS_TYPE_NOW(), every = fast ? 1 : 20;   // 1.20.80 names blocks the slow way: check every 20th build there
    for (const info of BUILDS.filter((x, i) => i % every === 0)) {
      let st; try { st = world.structureManager.get(info.id); } catch {}
      if (!st) { missing++; if (bad.length < 5) bad.push('missing ' + info.id); continue; }
      ok++;
      const { x: sx, y: sy, z: sz } = st.size;
      const step = Math.max(1, Math.floor((sx * sy * sz) / (fast ? 400 : 100)));   // 400 cells of each build
      for (let i = 0; i < sx * sy * sz; i += step) {
        const x = Math.floor(i / (sy * sz)), y = Math.floor(i / sz) % sy, z = i % sz;
        let p; try { p = st.getBlockPermutation({ x, y, z }); } catch {}
        cells++;
        const nm = p && permName(p, info.p);
        if (p && (nm === undefined || nm === 'minecraft:unknown' || nm === 'minecraft:info_update')) { unknown++; if (bad.length < 5) bad.push('unknown block ' + (nm || '?') + ' in ' + info.id); }
        if (++n % (HAS_TYPE_NOW() ? 2000 : 20) === 0) yield;
      }
    }
    console.warn(`BBTEST structures ${ok}/${Math.ceil(BUILDS.length / every)} found, ${missing} missing, ${unknown} unknown blocks in ${cells} checked` + (bad.length ? ' | ' + bad.join(' | ') : ''));
    // turning and flipping: the game's own "place this structure turned / mirrored" is the answer sheet
    if (fast && mc.StructureRotation && mc.StructureMirrorAxis) {
      const R = mc.StructureRotation, M = mc.StructureMirrorAxis, small = BUILDS.filter((b) => b.size[0] <= 38 && b.size[2] <= 38 && b.size[1] <= 60 && b.n < 9000);
      const ways = [['turn 1', { rotation: R.Rotate90 }, 1, false], ['turn 2', { rotation: R.Rotate180 }, 2, false], ['turn 3', { rotation: R.Rotate270 }, 3, false], ['mirror X', { mirror: M.X }, 2, true], ['mirror Z', { mirror: M.Z }, 0, true]];
      const off = new Map(); let checked = 0, differ = 0, gone = 0; const kinds = new Set();
      for (const info of small.filter((x, i) => i % Math.ceil(small.length / 60) === 0)) {
        let b; loadBuild(info.id, (x) => { b = x || null; }); for (const until = Date.now() + 5000; b === undefined && Date.now() < until;) yield;
        if (!b) continue;
        for (const [way, opt, turns, flip] of ways) {
          try { world.structureManager.place(info.id, dim, { x: 0, y: 200, z: 0 }, { includeEntities: false, ...opt }); } catch (err) { off.set(way + ' could not place: ' + err, 1); continue; }
          const s = { id: info.id, ox: 0, oy: 200, oz: 0, turns, flip };
          let k = 0;
          for (const layer of b.layers) for (const c of layer) {
            const wc = worldCell(s, b, c); let blk; try { blk = dim.getBlock(wc); } catch {}
            if (++k % 500 === 0) yield;
            if (!blk || !sameBlock(blk, wc.name)) { gone++; continue; }
            checked++; for (const key of CHECK) if (key in wc.states) kinds.add(wc.name.replace(/^.*?_(?=door|trapdoor|fence_gate|stairs|sign|button|rail|bed)/, '') + ' ' + key);
            const st = blk.permutation.getAllStates();
            for (const key of Object.keys(wc.states)) if (key in st && st[key] !== wc.states[key]) { differ++; const w = `${way} ${wc.name.replace('minecraft:', '').replace(/^(oak|spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|crimson|warped|pale_oak)_/, 'X_')} ${key} ${CHECK.includes(key) ? 'CHECKED' : ''}`; const v = off.get(w) || { n: 0, ex: `was ${c.states[key]} want ${st[key]} got ${wc.states[key]}` }; v.n++; off.set(w, v); }
          }
          yield;
        }
      }
      console.warn(`BBTURN ${checked} blocks compared, ${differ} states differ, ${gone} not there, kinds: ${[...kinds].sort().join(', ')}`);
      for (const [k, v] of [...off].sort((a, b) => (b[1].n || 0) - (a[1].n || 0)).slice(0, 60)) console.warn(`BBTURN ${k}: ${v.n || ''} ${v.ex || ''}`);
    }
    if (fast) {   // copying: what's read back is what stands there. swapping: every part of every wood, stone and color this game has
      try {
        const at = { x: 60, y: 210, z: 60 }, P = BlockPermutation; for (let i = 0; i < 3; i++) dim.getBlock({ x: 60 + i, y: 210, z: 60 }).setPermutation(P.resolve('minecraft:cobblestone')); dim.getBlock({ x: 60, y: 211, z: 60 }).setPermutation(P.resolve('minecraft:oak_log', { pillar_axis: 'x' }));
        try { world.structureManager.delete('mybuilds:selftest'); } catch {} builds.delete('mybuilds:selftest');
        world.structureManager.createFromWorld('mybuilds:selftest', dim, at, { x: 62, y: 212, z: 61 }, { includeBlocks: true, includeEntities: false, saveMode: mc.StructureSaveMode ? mc.StructureSaveMode.World : 'World' });
        let b; loadBuild('mybuilds:selftest', (x) => { b = x || null; }); for (const until = Date.now() + 5000; b === undefined && Date.now() < until;) yield;
        const log = b && b.layers[1][0]; console.warn(`BBTEST copy ${b && b.total === 4 && log && log.states.pillar_axis === 'x' ? 'ok' : 'FAIL'}: ${b && b.total} blocks, in the list ${worldIds().includes('mybuilds:selftest')}`);
        world.structureManager.delete('mybuilds:selftest');
      } catch (err) { console.warn('BBTEST copy FAIL ' + err); }
      const miss = [], fam = (n) => familyOf(n); let parts = 0;
      for (const [of, all, one] of [['wood', WOODS, 'birch'], ['stone', Object.keys(STONES), 'Andesite'], ['color', COLORS, 'red']]) for (const n of blockNames()) {
        const g = fam(n); if (!g || g.kind !== of) continue; parts++;
        const to = g.of === one ? all[0] : one; if (!sameIn(n, to, blockExists)) miss.push(n.replace('minecraft:', '') + '>' + to);
      }
      console.warn(`BBTEST swap parts ${parts}, no match: ${miss.length} ${miss.slice(0, 40).join(' ')}`);
      console.warn('BBTEST swap names not known here: ' + WOODS.filter((w) => !sameIn(w === 'birch' ? 'minecraft:oak_planks' : 'minecraft:birch_planks', w, blockExists)).join(' ') + ' | ' + Object.keys(STONES).filter((k) => !blockExists('minecraft:' + STONES[k].block[0])).join(', '));
    }
    // 16 spots, 40 apart (one ticking area of 160 x 160): small builds of different kinds, straight and turned
    const picks = [];
    for (const cat of [...new Set(BUILDS.map((b) => b.cat))]) { const c = BUILDS.filter((b) => b.cat === cat && b.size[0] <= 38 && b.size[2] <= 38 && b.size[1] <= 50); if (c.length) picks.push(c[0].id, c[Math.floor(c.length / 2)].id); }
    const jobs = picks.slice(0, 14).map((id) => [id, 0]).concat(picks.slice(0, 2).map((id) => [id, 1])).slice(0, 16);
    let pending = jobs.length, slot = 0;
    for (const [id, turns] of jobs) {
      const ox = (slot % 4) * 40, oz = Math.floor(slot / 4) * 40; slot++;
      loadBuild(id, (b) => {
        if (!b) { console.warn('BBTEST ' + id + ' FAIL could not read'); if (--pending === 0) console.warn('BBTEST done'); return; }
        const s = { id, ox, oy: 100, oz, turns, locked: true, layer: 0 };
        runJob((function* () {
          let k = 0;
          const stone = BlockPermutation.resolve('minecraft:stone');   // a floor under it, so sand and gravel stay put
          for (let x = 0; x < 40; x++) for (let z = 0; z < 40; z++) { try { dim.getBlock({ x: ox + x, y: 99, z: oz + z }).setPermutation(stone); } catch {} }
          const cellsW = []; for (const layer of b.layers) for (const c of layer) cellsW.push(worldCell(s, b, c));
          const placed = yield* placeCells(dim, cellsW, null, false);
          let good = 0, miss = 0, plants = 0; const missEx = [];
          const PLANT = /(fern|grass|flower|sapling|tulip|daisy|bluet|orchid|allium|poppy|dandelion|bush|mushroom|roots|sprouts|vine|lily|petals|cornflower|snow_layer|carpet|_path|button|torch|lever|ladder)/;   // pop off (or turn to dirt) without the right block under/over them
          for (const layer of b.layers) for (const c of layer) {
            const wc = worldCell(s, b, c);
            let blk; try { blk = dim.getBlock(wc); } catch {}
            if (matches(blk, wc)) good++; else if (PLANT.test(wc.name) && blk && (blk.isAir || /_path$/.test(wc.name) || sameBlock(blk, 'minecraft:snow_layer'))) plants++; else { miss++; if (missEx.length < 3) missEx.push(`${wc.name}${JSON.stringify(wc.states)} got ${blk ? (blockName(blk) || '?') + JSON.stringify(blk.permutation.getAllStates()) : 'nothing'}`); }
            if (++k % 300 === 0) yield;
          }
          const fake = { dimension: dim, getComponent: () => undefined };
          const r = needs(fake, { ...s, locked: false }, b, false);
          const two = partLayers(b, { i: 0, n: 2 }), two2 = partLayers(b, { i: 1, n: 2 });
          console.warn(`BBTEST ${id} turn ${turns}: ${b.sx}x${b.sy}x${b.sz} ${b.total} blocks, placed ${placed}, match ${good}/${b.total}${plants ? ` (${plants} plants fell off the test floor)` : ''}${miss ? ' MISS ' + missEx.join(' | ') : ''}, item kinds ${r.length}, ${carry(r, new Set())}, floors ${two.join('-')} + ${two2.join('-')}`);
          if (--pending === 0) console.warn('BBTEST done');
        })());
      });
    }
  })());
}, { namespaces: ['bb'] });
