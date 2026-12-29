// A small stand-in for Minecraft Bedrock's script API, to try the add-on's menus and logic in Node (the real server
// test, addontest.yml, can't press buttons in forms). Only what bedrock-addon/BP/scripts uses.
// setup(root, {old}) copies the scripts next to fake '@minecraft/server' modules and loads them.
//   old: true = like Bedrock 1.20.80 - 1.21.8x (script API 1: no startup event, toggles take plain values)
import fs from 'fs'; import os from 'os'; import path from 'path'; import { pathToFileURL } from 'url';

const SERVER = `
const G = globalThis.__bb;
export const world = G.world, system = G.system, BlockPermutation = G.BlockPermutation, MolangVariableMap = G.MolangVariableMap,
  ItemStack = G.ItemStack, GameMode = G.GameMode, CommandPermissionLevel = G.CommandPermissionLevel, CustomCommandStatus = { Success: 0 },
  BlockTypes = G.BlockTypes, StructureSaveMode = { Memory: 'Memory', World: 'World' }, StructureMirrorAxis = G.Axis, StructureRotation = G.Rotation;
`;
const UI = `
const G = globalThis.__bb;
export const FormCancelationReason = { UserBusy: 'UserBusy', UserClosed: 'UserClosed' };
const bad = () => { throw new Error('dropdown wants defaultValueIndex'); };
export class ActionFormData { constructor() { this.kind = 'action'; this.buttons = []; } title(t) { this.t = t; return this; } body(b) { this.b = b; return this; }
  button(t, i) { if (typeof t !== 'string') throw new Error('button text'); this.buttons.push(t); return this; } show(p) { return G.answer(this, p); } }
export class ModalFormData { constructor() { this.kind = 'modal'; this.fields = []; } title(t) { this.t = t; return this; } submitButton() { return this; }
  textField(label, hint, o) { this.fields.push({ type: 'text', label, value: G.val(o, 'string') }); return this; }
  toggle(label, o) { this.fields.push({ type: 'toggle', label, value: G.val(o, 'boolean') ?? false }); return this; }
  slider(label, min, max, a, b) { this.fields.push({ type: 'slider', label, min, max, value: G.old ? b : (a && a.defaultValue) ?? min }); return this; }
  dropdown(label, items, o) { this.fields.push({ type: 'dropdown', label, items, value: G.old ? o : (o && (typeof o !== 'object' || 'defaultValue' in o) ? bad() : (o && o.defaultValueIndex) ?? 0) }); return this; }
  show(p) { return G.answer(this, p); } }
`;

export async function setup(root, { old = false, ghosts = !old, builds, structures } = {}) {
  const G = (globalThis.__bb = { old });
  // ---- blocks
  class Perm {
    constructor(id, st) { this.type = { id }; this.st = st || {}; }
    getAllStates() { return { ...this.st }; }
    getState(k) { return this.st[k]; }
    withState(k, v) { return new Perm(this.type.id, { ...this.st, [k]: v }); }
    matches(n, st) { return this.type.id === n && Object.entries(st || {}).every(([k, v]) => this.st[k] === v); }
    getItemStack(n) { return G.noItem && G.noItem(this.type.id) ? undefined : new G.ItemStack(G.itemOf ? G.itemOf(this.type.id) : this.type.id, n); }
  }
  G.known = new Set(['minecraft:air']);
  G.defaults = {};   // id -> default states (a block's states; others are refused, like the real game)
  G.BlockPermutation = { resolve(n, st) {
    if (n.startsWith('bb:g_')) return new Perm(n);
    if (!G.known.has(n)) throw new Error('unknown block ' + n);
    const d = G.defaults[n];
    if (d) for (const k of Object.keys(st || {})) if (!(k in d)) throw new Error('no state ' + k + ' on ' + n);
    return new Perm(n, { ...(d || {}), ...(st || {}) }); } };
  G.BlockTypes = { getAll: () => [...G.known].map((id) => ({ id })), get: (id) => (G.known.has(id) ? { id } : undefined) };
  G.MolangVariableMap = class { setColorRGBA(k, c) { this.c = c; } };
  G.ItemStack = class { constructor(t, n = 1) { this.typeId = typeof t === 'string' ? t : t.id; this.amount = n; this.maxAmount = /sign|banner/.test(this.typeId) ? 16 : 64; } getComponent() {} clone() { const c = new G.ItemStack(this.typeId, this.amount); return c; } };
  G.GameMode = { creative: 'creative', survival: 'survival' }; G.CommandPermissionLevel = { Any: 0 };
  G.Axis = { None: 'None', X: 'X', Z: 'Z', XZ: 'XZ' }; G.Rotation = { None: 'None', Rotate90: 'Rotate90', Rotate180: 'Rotate180', Rotate270: 'Rotate270' };
  G.val = (o, type) => { if (o === undefined) return undefined; if (old) { if (typeof o === 'object') throw new Error('old form call'); return o; } if (typeof o !== 'object') throw new Error('new form call'); if (o.defaultValue !== undefined && typeof o.defaultValue !== type) throw new Error('bad default ' + typeof o.defaultValue); return o.defaultValue; };
  class Container {
    constructor(n) { this.size = n; this.s = new Array(n); }
    getItem(i) { if (i < 0 || i >= this.size) throw new Error('slot'); return this.s[i]; } setItem(i, it) { this.s[i] = it; }
    get emptySlotsCount() { return this.s.filter((x) => !x).length; }
    addItem(it) { let left = it.amount; for (const x of this.s) if (x && x.typeId === it.typeId && x.amount < x.maxAmount) { const m = Math.min(left, x.maxAmount - x.amount); x.amount += m; left -= m; if (!left) return undefined; }
      for (let i = 0; i < this.size; i++) if (!this.s[i]) { const c = it.clone(); c.amount = left; this.s[i] = c; return undefined; } const c = it.clone(); c.amount = left; return c; }
    swapItems(a, b, o) { const t = this.s[a]; this.s[a] = o.s[b]; o.s[b] = t; }
    moveItem(a, b, o) { o.s[b] = this.s[a]; this.s[a] = undefined; }
    transferItem(i, o) { const r = o.addItem(this.s[i]); this.s[i] = r; return r; }
  }
  G.Container = Container;
  const dims = {};
  class Dim {
    constructor(id) { this.id = id; this.m = new Map(); this.boxes = new Map(); this.particles = 0; this.heightRange = { min: -64, max: 320 }; }
    getBlock({ x, y, z }) {
      if (![x, y, z].every(Number.isInteger)) { x = Math.floor(x); y = Math.floor(y); z = Math.floor(z); }
      if (G.unloaded && G.unloaded(x, y, z)) return undefined;
      const k = x + ',' + y + ',' + z, d = this;
      return { x, y, z, location: { x, y, z }, dimension: d, get permutation() { return d.m.get(k) || AIR; }, get typeId() { return this.permutation.type.id; },
        get isAir() { return this.typeId === 'minecraft:air'; }, get isLiquid() { return /water|lava/.test(this.typeId); }, setPermutation(p) { if (p.type.id === 'minecraft:air') d.m.delete(k); else d.m.set(k, p); G.edits++; },
        getComponent(n) { return /inventory/.test(n) && d.boxes.has(k) ? { container: d.boxes.get(k) } : undefined; } };
    }
    spawnParticle() { this.particles++; }
  }
  const AIR = new Perm('minecraft:air'); G.edits = 0;
  for (const n of ['overworld', 'nether', 'the_end']) dims['minecraft:' + n] = new Dim('minecraft:' + n);
  // ---- time
  let now = 0, rid = 1; const runs = new Map(), jobs = new Map();
  const ev = () => { const l = []; return { l, subscribe(f) { l.push(f); return f; }, unsubscribe() {}, fire: (e) => l.forEach((f) => f(e)) }; };
  G.system = { get currentTick() { return now; }, run(f) { return this.runTimeout(f, 1); }, runTimeout(f, t = 1) { runs.set(rid, { f, at: now + t }); return rid++; }, runInterval(f, t = 1) { runs.set(rid, { f, at: now + t, every: t }); return rid++; },
    clearRun(i) { runs.delete(i); }, runJob(g) { jobs.set(rid, g); return rid++; }, clearJob(i) { jobs.delete(i); }, afterEvents: { scriptEventReceive: ev() } };
  if (old) delete G.system.runJob; else G.system.beforeEvents = { startup: ev() };
  G.tick = async (n = 1) => { for (let i = 0; i < n; i++) { now++; for (const [id, r] of [...runs]) if (r.at <= now && runs.has(id)) { if (r.every) r.at = now + r.every; else runs.delete(id); r.f(); }
    for (const [id, g] of [...jobs]) { for (let k = 0; k < 20; k++) if (g.next().done) { jobs.delete(id); break; } } await new Promise((r) => setImmediate(r)); } };
  // ---- world
  const store = new Map((structures || []).map((s) => [s.id, s]));
  G.store = store; G.saved = new Set();
  const struct = (s) => ({ id: s.id, size: s.size, getBlockPermutation: ({ x, y, z }) => { const c = s.at(x, y, z); return c ? new Perm(c[0], c[1]) : AIR; } });
  const props = () => { const m = new Map(); return { m, getDynamicProperty: (k) => m.get(k), setDynamicProperty(k, v) { if (typeof v === 'string' && v.length > 32767) throw new Error('too long ' + k); if (v === undefined) m.delete(k); else m.set(k, v); }, getDynamicPropertyIds: () => [...m.keys()] }; };
  G.players = [];
  G.world = { ...props(), getAllPlayers: () => G.players, getPlayers: () => G.players, getDimension: (n) => dims[n.includes(':') ? n : 'minecraft:' + n], sendMessage() {},
    structureManager: { get: (id) => (store.has(id) ? struct(store.get(id)) : undefined), getWorldStructureIds: () => [...G.saved], delete(id) { G.saved.delete(id); return store.delete(id); },
      createFromWorld(id, dim, a, b, o) { const size = { x: b.x - a.x + 1, y: b.y - a.y + 1, z: b.z - a.z + 1 }; if (size.x > 64 || size.z > 64) throw new Error('too big'); if (store.has(id)) throw new Error('exists');
        const m = new Map(); for (let x = 0; x < size.x; x++) for (let y = 0; y < size.y; y++) for (let z = 0; z < size.z; z++) { const p = dim.getBlock({ x: a.x + x, y: a.y + y, z: a.z + z }).permutation; if (p.type.id !== 'minecraft:air') m.set(x + ',' + y + ',' + z, [p.type.id, p.st]); }
        store.set(id, { id, size, at: (x, y, z) => m.get(x + ',' + y + ',' + z) }); G.saved.add(id); return struct(store.get(id)); } },
    afterEvents: { itemUse: ev(), playerSpawn: ev(), playerLeave: ev(), playerInteractWithBlock: ev(), playerPlaceBlock: ev() }, beforeEvents: { playerLeave: ev(), playerInteractWithBlock: ev(), itemUse: ev() } };
  if (old) delete G.world.afterEvents.playerInteractWithBlock;
  G.dims = dims;
  let pid = 1;
  G.addPlayer = (name, at = { x: 0, y: 64, z: 0 }) => {
    const inv = new Container(36);
    const p = { id: 'p' + pid++, name, typeId: 'minecraft:player', location: { ...at }, rot: { x: 0, y: 0 }, dimension: dims['minecraft:overworld'], mode: 'survival', isSneaking: false, selectedSlotIndex: 0, msgs: [], bars: [], sounds: [], look: null, particles: 0,
      ...props(), inv, getRotation() { return this.rot; }, getGameMode() { return this.mode; }, matches(q) { return q.gameMode === this.mode; }, sendMessage(m) { this.msgs.push(String(m)); }, playSound(s) { this.sounds.push(s); },
      onScreenDisplay: { setActionBar: (t) => p.bars.push(t), setTitle: (t, o) => p.msgs.push('TITLE ' + t + ' ' + ((o && o.subtitle) || '')) },
      getComponent(n) { return /inventory/.test(n) ? { container: inv } : undefined; }, getHeadLocation() { return { x: this.location.x, y: this.location.y + 1.62, z: this.location.z }; },
      getBlockFromViewDirection() { return this.look ? { block: this.dimension.getBlock(this.look), face: this.lookFace || 'Up' } : undefined; }, spawnParticle() { this.particles++; }, teleport(l) { this.location = { ...l }; }, isValid: true };
    if (old) { delete p.getGameMode; delete p.spawnParticle; p.selectedSlot = 0; delete p.selectedSlotIndex; }
    G.players.push(p); return p;
  };
  // ---- forms: G.plan is a list of answers. 'text' = press the button with that text in it; null = close; for a modal form: an object
  // {part of a label: value} (what isn't named keeps its value), or a function(form) -> either
  G.plan = []; G.log = [];
  G.answer = async (form, p) => {
    G.log.push(form);
    if (!G.plan.length) return { canceled: true, cancelationReason: 'UserClosed' };
    let a = G.plan.shift(); if (typeof a === 'function') a = a(form);
    if (a === null) return { canceled: true, cancelationReason: 'UserClosed' };
    if (form.kind === 'action') { const i = form.buttons.findIndex((b) => b.includes(a)); if (i < 0) throw new Error(`no button "${a}" in "${form.t}": ${form.buttons.map((b) => b.split('\\n')[0]).join(' | ')}`); return { canceled: false, selection: i }; }
    if (typeof a !== 'object') throw new Error(`"${form.t}" wants values, got ${a}`);
    for (const k of Object.keys(a)) if (!form.fields.some((f) => f.label.includes(k))) throw new Error(`no field "${k}" in "${form.t}": ${form.fields.map((f) => f.label).join(' | ')}`);
    return { canceled: false, formValues: form.fields.map((f) => { const k = Object.keys(a).find((q) => f.label.includes(q)); return k === undefined ? f.value : a[k]; }) };
  };
  // ---- load the scripts
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bbfake-'));
  fs.cpSync(path.join(root, 'bedrock-addon/BP/scripts'), path.join(dir, 'scripts'), { recursive: true });
  fs.writeFileSync(path.join(dir, 'package.json'), '{"type":"module"}');
  for (const [n, src] of [['server', SERVER], ['server-ui', UI]]) { const d = path.join(dir, 'node_modules/@minecraft', n); fs.mkdirSync(d, { recursive: true }); fs.writeFileSync(path.join(d, 'package.json'), JSON.stringify({ name: '@minecraft/' + n, type: 'module', main: 'index.js' })); fs.writeFileSync(path.join(d, 'index.js'), src); }
  fs.writeFileSync(path.join(dir, 'scripts/builds.js'), 'export const BUILDS = ' + JSON.stringify(builds || []) + ';');
  if (!ghosts) fs.writeFileSync(path.join(dir, 'scripts/ghosts.js'), 'export const GHOSTS = new Set();');
  await import(pathToFileURL(path.join(dir, 'scripts/main.js')).href);
  /** Opens the menu with the Blueprint and gives these answers; fails if some weren't asked for. */
  G.menu = async (p, ...plan) => { G.plan = plan; G.log = []; G.world.afterEvents.itemUse.fire({ source: p, itemStack: new G.ItemStack('bb:blueprint') }); for (let i = 0; i < 60 && (G.plan.length || i < 12); i++) await G.tick(1); if (G.plan.length) throw new Error('answers left: ' + G.plan.map(String).join(' / ') + ' after "' + (G.log.at(-1) || {}).t + '"'); return G.log.at(-1); };
  G.Perm = Perm;
  return G;
}
