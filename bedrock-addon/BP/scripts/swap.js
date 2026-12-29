// Swapping blocks in a build: which blocks belong together (all the oak parts, all the stone brick parts, all the red
// things), so a whole wood, stone or color can be changed at once and every part follows.
// Names differ a bit between Bedrock versions (wooden_door / oak_door...): every name is tried, the first one this
// game knows is used.
const M = 'minecraft:';

// ---- wood
export const WOODS = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'mangrove', 'cherry', 'pale_oak', 'bamboo', 'crimson', 'warped'];
const WOOD_PARTS = ['planks', 'log', 'wood', 'stripped_log', 'stripped_wood', 'stairs', 'slab', 'double_slab', 'fence', 'fence_gate', 'door', 'trapdoor', 'button', 'pressure_plate',
  'standing_sign', 'wall_sign', 'hanging_sign', 'leaves', 'sapling', 'shelf'];
const OAK_OLD = { fence_gate: 'fence_gate', door: 'wooden_door', trapdoor: 'trapdoor', button: 'wooden_button', pressure_plate: 'wooden_pressure_plate', standing_sign: 'standing_sign', wall_sign: 'wall_sign' };
/** The names a wood's part can have, best first. */
function woodNames(w, part) {
  const nether = w === 'crimson' || w === 'warped';
  if (part === 'log') return nether ? [w + '_stem'] : w === 'bamboo' ? ['bamboo_block'] : [w + '_log'];
  if (part === 'wood') return nether ? [w + '_hyphae'] : w === 'bamboo' ? ['bamboo_block'] : [w + '_wood'];
  if (part === 'stripped_log') return nether ? [`stripped_${w}_stem`] : w === 'bamboo' ? ['stripped_bamboo_block'] : [`stripped_${w}_log`];
  if (part === 'stripped_wood') return nether ? [`stripped_${w}_hyphae`] : w === 'bamboo' ? ['stripped_bamboo_block'] : [`stripped_${w}_wood`];
  if ((part === 'leaves' || part === 'sapling') && (nether || w === 'bamboo')) return [];   // these woods have none: the old ones stay
  const out = [`${w}_${part}`];
  if (w === 'oak' && OAK_OLD[part]) out.push(OAK_OLD[part]);
  if (w === 'dark_oak' && part.endsWith('_sign')) out.push('darkoak_' + part);
  if (w === 'mangrove' && part === 'sapling') out.push('mangrove_propagule');
  return out;
}

// ---- stone and the like: [the full block, slab, double slab, stairs, wall]
const stone = (block, s, stairs) => ({ block: [block], slab: [s + '_slab'], double_slab: [s + '_double_slab'], stairs: stairs || [s + '_stairs'], wall: [s + '_wall'] });
export const STONES = {
  Stone: { block: ['stone'], slab: ['normal_stone_slab'], double_slab: ['normal_stone_double_slab'], stairs: ['normal_stone_stairs'], wall: ['cobblestone_wall'] },
  Cobblestone: stone('cobblestone', 'cobblestone', ['stone_stairs']),
  'Mossy cobblestone': stone('mossy_cobblestone', 'mossy_cobblestone'),
  'Stone bricks': stone('stone_bricks', 'stone_brick'),
  'Mossy stone bricks': stone('mossy_stone_bricks', 'mossy_stone_brick'),
  Andesite: stone('andesite', 'andesite'), Diorite: stone('diorite', 'diorite'), Granite: stone('granite', 'granite'),
  'Cobbled deepslate': stone('cobbled_deepslate', 'cobbled_deepslate'),
  'Polished deepslate': stone('polished_deepslate', 'polished_deepslate'),
  'Deepslate bricks': stone('deepslate_bricks', 'deepslate_brick'),
  'Deepslate tiles': stone('deepslate_tiles', 'deepslate_tile'),
  Blackstone: stone('blackstone', 'blackstone'),
  'Polished blackstone': stone('polished_blackstone', 'polished_blackstone'),
  'Polished blackstone bricks': stone('polished_blackstone_bricks', 'polished_blackstone_brick'),
  Tuff: stone('tuff', 'tuff'), 'Tuff bricks': stone('tuff_bricks', 'tuff_brick'),
  Bricks: stone('brick_block', 'brick'), 'Mud bricks': stone('mud_bricks', 'mud_brick'), 'Resin bricks': stone('resin_bricks', 'resin_brick'),
  'Nether bricks': stone('nether_brick', 'nether_brick'), 'Red nether bricks': stone('red_nether_brick', 'red_nether_brick'),
  'End stone bricks': { block: ['end_bricks'], slab: ['end_stone_brick_slab'], double_slab: ['end_stone_brick_double_slab'], stairs: ['end_brick_stairs'], wall: ['end_stone_brick_wall'] },
  Sandstone: stone('sandstone', 'sandstone'), 'Red sandstone': stone('red_sandstone', 'red_sandstone'),
  Prismarine: stone('prismarine', 'prismarine'),
};
const STONE_PARTS = ['block', 'slab', 'double_slab', 'stairs', 'wall'];

// ---- colors
export const COLORS = ['white', 'light_gray', 'gray', 'black', 'brown', 'red', 'orange', 'yellow', 'lime', 'green', 'cyan', 'light_blue', 'blue', 'purple', 'magenta', 'pink'];
const COLOR_PARTS = ['wool', 'carpet', 'concrete', 'concrete_powder', 'terracotta', 'glazed_terracotta', 'stained_glass', 'stained_glass_pane', 'candle', 'shulker_box', 'bed',
  'wool_slab', 'wool_double_slab', 'wool_stairs', 'concrete_slab', 'concrete_double_slab', 'concrete_stairs'];
const colorNames = (c, part) => (c === 'light_gray' && part === 'glazed_terracotta' ? ['silver_glazed_terracotta', 'light_gray_glazed_terracotta'] : [`${c}_${part}`]);

// ---- name -> what it is: { kind: 'wood' | 'stone' | 'color', of: 'oak', part: 'stairs' }
const known = new Map();
for (const w of WOODS) for (const p of WOOD_PARTS) for (const n of woodNames(w, p)) if (!known.has(n)) known.set(n, { kind: 'wood', of: w, part: p });
for (const [k, set] of Object.entries(STONES)) for (const p of STONE_PARTS) for (const n of set[p]) if (!known.has(n)) known.set(n, { kind: 'stone', of: k, part: p });
for (const c of COLORS) for (const p of COLOR_PARTS) for (const n of colorNames(c, p)) if (!known.has(n)) known.set(n, { kind: 'color', of: c, part: p });
export const familyOf = (name) => known.get(name.replace(M, ''));

/** The same part in another wood / stone / color; exists(name) says whether this game has a block. undefined: no such part. */
export function sameIn(name, to, exists) {
  const f = familyOf(name);
  if (!f) return undefined;
  const names = f.kind === 'wood' ? woodNames(to, f.part) : f.kind === 'stone' ? (STONES[to] || {})[f.part] || [] : colorNames(to, f.part);
  for (const n of names) if (exists(M + n)) return M + n;
  return undefined;
}
/** What a block could be swapped with: the same part in every other wood, stone or color. */
export function similar(name, exists) {
  const f = familyOf(name), out = [];
  if (!f) return out;
  for (const o of f.kind === 'wood' ? WOODS : f.kind === 'stone' ? Object.keys(STONES) : COLORS) { const n = o !== f.of && sameIn(name, o, exists); if (n && n !== name && !out.includes(n)) out.push(n); }
  if (f.part === 'stairs' || f.part === 'slab') {   // stairs and slabs also from the other kind
    if (f.kind === 'wood') for (const o of Object.keys(STONES)) { const n = (STONES[o][f.part] || []).map((x) => M + x).find(exists); if (n) out.push(n); }
    if (f.kind === 'stone') for (const w of WOODS) { const n = woodNames(w, f.part).map((x) => M + x).find(exists); if (n) out.push(n); }
  }
  return out;
}
