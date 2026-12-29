// Clicks through the Bedrock add-on's menus in a fake game (fakegame.mjs) and checks what happened.
// usage: node tools/bedrock/test_menu.mjs          (tries both the new and the old script API)
import path from 'path'; import { fileURLToPath } from 'url'; import { fork } from 'child_process';
import { setup } from './fakegame.mjs';
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
if (!process.argv[2]) {   // each API in its own process (the scripts load once)
  let bad = 0;
  for (const m of ['new', 'old']) await new Promise((r) => fork(fileURLToPath(import.meta.url), [m]).on('exit', (c) => { bad += c ? 1 : 0; r(); }));
  process.exit(bad ? 1 : 0);
}
const old = process.argv[2] === 'old';
// a hut, 5 x 4 x 6: a stone floor, oak walls with a door gap, stairs and slabs on top
const S = 'minecraft:';
const hut = { id: 'bb:hut', size: { x: 5, y: 4, z: 6 }, at(x, y, z) {
  const edge = x === 0 || x === 4 || z === 0 || z === 5;
  if (y === 0) return [S + 'stone', {}];
  if (y < 3) return edge && !(x === 2 && z === 0) ? [S + (x === 0 && z === 0 ? 'oak_log' : 'oak_planks'), x === 0 && z === 0 ? { pillar_axis: 'y' } : {}] : null;
  return x === 0 ? [S + 'oak_stairs', { weirdo_direction: 0, upside_down_bit: false }] : x === 4 ? [S + 'oak_stairs', { weirdo_direction: 1, upside_down_bit: false }] : [S + 'oak_slab', { 'minecraft:vertical_half': 'bottom' }];
} };
const pole = { id: 'bb:pole', size: { x: 1, y: 6, z: 1 }, at: () => [S + 'cobblestone', {}] };
const count = (s) => { let n = 0; for (let x = 0; x < s.size.x; x++) for (let y = 0; y < s.size.y; y++) for (let z = 0; z < s.size.z; z++) if (s.at(x, y, z)) n++; return n; };
const pal = [[S + 'stone', {}], [S + 'oak_log', { pillar_axis: 'y' }], [S + 'oak_planks', {}], [S + 'oak_stairs', { weirdo_direction: 0, upside_down_bit: false }], [S + 'oak_stairs', { weirdo_direction: 1, upside_down_bit: false }], [S + 'oak_slab', { 'minecraft:vertical_half': 'bottom' }], [S + 'cobblestone', {}]];
const builds = [{ id: 'bb:hut', name: 'Test Hut', cat: 'Houses', by: 'Sam', size: [5, 4, 6], n: count(hut), p: pal }, { id: 'bb:pole', name: 'Pole', cat: 'Towers', by: 'Kim', size: [1, 6, 1], n: 6, p: pal }];
for (let i = 0; i < 120; i++) builds.push({ id: 'bb:f' + i, name: 'Filler ' + String(i).padStart(3, '0'), cat: 'Fillers', by: 'x', size: [1, 1, 1], n: i * 50 + 1, p: pal });
const G = await setup(root, { old, builds, structures: [hut, pole] });
for (const n of ['stone', 'oak_log', 'oak_planks', 'oak_slab', 'oak_stairs', 'cobblestone', 'spruce_planks', 'spruce_log', 'spruce_slab', 'spruce_stairs', 'birch_planks', 'birch_log', 'birch_stairs', 'birch_slab', 'dirt', 'chest', 'glass', 'white_wool', 'red_wool', 'cobblestone_stairs', 'cobblestone_slab', 'bedrock', 'stone_stairs', 'stone_slab'])
  G.known.add(S + n);
for (const w of ['oak', 'spruce', 'birch', 'cobblestone', 'stone']) { G.defaults[S + w + '_stairs'] = { weirdo_direction: 0, upside_down_bit: false }; G.defaults[S + w + '_slab'] = { 'minecraft:vertical_half': 'bottom' }; }
for (const w of ['oak', 'spruce', 'birch']) { G.defaults[S + w + '_log'] = { pillar_axis: 'y' }; G.defaults[S + w + '_planks'] = {}; }
for (const n of ['stone', 'cobblestone', 'glass', 'white_wool', 'red_wool', 'dirt']) G.defaults[S + n] = {};

let good = 0; const fails = [];
const ok = (cond, what) => { if (cond) good++; else fails.push(what); };
process.on('unhandledRejection', (e) => fails.push('menu error: ' + (e.stack || e).split('\n').slice(0, 4).join(' ')));
const part = async (name, fn) => { try { await fn(); } catch (e) { fails.push(name + ': ' + (e.stack || e).split('\n').slice(0, 3).join(' ')); } };
const p = G.addPlayer('Ann');
const S0 = (q = p) => JSON.parse(q.getDynamicProperty('bb:session') || 'null');
const world = G.dims['minecraft:overworld'], nether = G.dims['minecraft:nether'];
const ghosts = (d = world) => [...d.m.values()].filter((x) => x.type.id.startsWith('bb:g_')).length;
const real = (d = world) => [...d.m.values()].filter((x) => !x.type.id.startsWith('bb:g_')).length;
const last = () => G.log.at(-1);
const put = (x, y, z, n, st) => world.getBlock({ x, y, z }).setPermutation(G.BlockPermutation.resolve(S + n, st));
/** Builds the layer (or all) the way the game's own copy of the structure says, at the session's spot (turned the same way). */
const auto = async (what) => { p.mode = 'creative'; await G.menu(p, what); await G.tick(40); p.mode = 'survival'; };

await part('join', async () => { G.world.afterEvents.playerSpawn.fire({ player: p, initialSpawn: true }); await G.tick(2); ok(p.inv.getItem(0).typeId === 'bb:blueprint', 'a Blueprint on joining'); });
const T = { G, p, ok, part, S0, world, nether, ghosts, real, last, put, auto, old, hut, builds, S };
for (const f of ['1.1', '1.2', '1.3', '1.4', '1.5', '1.6', '1.7']) { try { await (await import(`./tests/${f}.mjs`)).default(T); } catch (e) { if (e.code !== 'ERR_MODULE_NOT_FOUND') fails.push(f + ': ' + e.stack); } }
console.log(`${old ? 'old' : 'new'} API: ${good} ok, ${fails.length} failed`); for (const f of fails) console.log('  FAIL ' + f);
process.exit(fails.length ? 1 : 0);
