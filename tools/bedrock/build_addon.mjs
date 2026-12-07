// Builds the Bedrock add-on for one range of Minecraft Bedrock versions: every open-license template as a structure
// (written with the block names of the oldest version in the range, so every version in it can read them; newer
// games upgrade the names by themselves), the build list for the menu, the credits, the manifests, and one
// .mcaddon file (open it and Minecraft Bedrock adds both packs).
//
// usage: node tools/bedrock/build_addon.mjs <variant> <names table from downgrade.py>
//   variant: classic (Bedrock 1.20.80 - 1.21.9x, script API 1)  or  modern (Bedrock 1.21.100 and newer, script API 2)
import fs from 'fs'; import path from 'path'; import zlib from 'zlib'; import { fileURLToPath } from 'url'; import { execSync } from 'child_process';
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const { buildToMcstructure } = await import(path.join(root, 'renderer/bedrock.js'));
const { schematicToBuild } = await import(path.join(root, 'renderer/schem.js'));
const map = JSON.parse(fs.readFileSync(path.join(root, 'renderer/bedrock-blocks.json'), 'utf8'));
const [variant, tableFile] = process.argv.slice(2);

const VARIANTS = {
  // min game, block version of the names written (1.x.y.24 = that version's last beta: everything after it gets upgraded),
  // script modules, label for the file name
  classic: { engine: [1, 20, 80], blockVersion: (1 << 24) | (20 << 16) | (80 << 8) | 24, server: '1.10.0', ui: '1.1.0', label: '1.20.80-1.21.94', itemFormat: '1.20.50' },
  modern: { engine: [1, 21, 100], blockVersion: (1 << 24) | (21 << 16) | (100 << 8) | 24, server: '2.1.0', ui: '2.0.0', label: '1.21.100-26.x', itemFormat: '1.21.60' },
};
const V = VARIANTS[variant];
if (!V || !tableFile) { console.error('usage: build_addon.mjs classic|modern <table.json>'); process.exit(1); }
const table = JSON.parse(fs.readFileSync(tableFile, 'utf8'));
const down = (name, states) => { const k = name + JSON.stringify(states); return k in table ? table[k] : [name, states]; };

const A = path.join(root, 'bedrock-addon');
const OUT = path.join(root, 'dist', 'addon-' + variant);
fs.rmSync(OUT, { recursive: true, force: true });
const cp = (src, dst) => fs.cpSync(src, dst, { recursive: true });
cp(path.join(A, 'BP'), path.join(OUT, 'BP')); cp(path.join(A, 'RP'), path.join(OUT, 'RP'));
const BP = path.join(OUT, 'BP'), RP = path.join(OUT, 'RP');

// ---- the builds
const rows = fs.readFileSync(path.join(root, 'renderer/templates/mod-index.tsv'), 'utf8').split('\n').filter((l) => l.trim()).map((l) => l.split('\t'));
const sdir = path.join(BP, 'structures/bb'); fs.rmSync(sdir, { recursive: true, force: true }); fs.mkdirSync(sdir, { recursive: true });
const ldir = path.join(BP, 'licenses'); fs.rmSync(ldir, { recursive: true, force: true }); fs.mkdirSync(ldir, { recursive: true });
const credits = ['Build Blueprint for Minecraft Bedrock', '', 'Builds, each used under its creator\'s open license (license texts in the licenses folder).',
  'Builds whose id starts with bb_ were made for Build Blueprint.', ''];
const list = [];
let skipped = 0;
const sid = (id) => id.toLowerCase().replace(/[^a-z0-9_]+/g, '_').slice(0, 60);
for (const c of rows) {
  const [id, file, name, cat, , , by, lic, src, desc] = c;
  let u8 = fs.readFileSync(path.join(root, 'renderer/templates/schem', file)); if (u8[0] === 0x1f) u8 = zlib.gunzipSync(u8);
  let r;
  try { r = buildToMcstructure(schematicToBuild(new Uint8Array(u8), file, ''), map, { down, version: V.blockVersion }); } catch (e) { skipped++; continue; }
  if (r.lost > r.count * 0.02) { skipped++; continue; }   // too many blocks this Minecraft doesn't have yet
  const s = sid(id);
  fs.writeFileSync(path.join(sdir, s + '.mcstructure'), r.bytes);
  list.push({ id: 'bb:' + s, name, cat: cat || 'Builds', by: by || '', size: r.size, n: r.count - r.lost, ...(desc ? { desc } : {}),
    ...(variant === 'classic' ? { p: r.palette.filter((e) => e.name !== 'minecraft:air').map((e) => [e.name, e.states]) } : {}) });   // 1.20.80 scripts can't read block names
  const project = (src || '').replace(/\/$/, '').split('/').pop();
  credits.push(`bb:${s} - "${name}" by ${by || '?'} (${lic || '?'}) ${src || ''}`);
  const licFile = path.join(root, 'renderer/templates/licenses', project + '.txt');
  if (project && fs.existsSync(licFile)) fs.copyFileSync(licFile, path.join(ldir, project + '.txt'));
}
credits.push('', 'Bedrock block names: GeyserMC mappings (MIT) https://github.com/GeyserMC/mappings',
  'Older Bedrock block names: pmmp BedrockBlockUpgradeSchema (CC0) and Mojang bedrock-samples block lists');
fs.writeFileSync(path.join(BP, 'CREDITS.txt'), credits.join('\n') + '\n');
fs.copyFileSync(path.join(root, 'renderer/bedrock-blocks-LICENSE.txt'), path.join(ldir, 'GeyserMC-mappings.txt'));
fs.writeFileSync(path.join(BP, 'scripts/builds.js'), '// made by tools/bedrock/build_addon.mjs: the builds in this pack\nexport const BUILDS = ' + JSON.stringify(list) + ';\n');

// ---- per-version bits
if (variant === 'classic') {   // no ghost blocks (older games: markers only)
  fs.rmSync(path.join(BP, 'blocks'), { recursive: true, force: true });
  fs.writeFileSync(path.join(BP, 'scripts/ghosts.js'), 'export const GHOSTS = new Set();\n');
}
for (const side of ['BP', 'RP']) {
  const f = path.join(OUT, side, 'manifest.json'), m = JSON.parse(fs.readFileSync(f, 'utf8'));
  m.header.min_engine_version = V.engine;
  m.header.name = 'Build Blueprint' + (side === 'RP' ? ' (pictures)' : '');
  if (side === 'BP') for (const d of m.dependencies) {
    if (d.module_name === '@minecraft/server') d.version = V.server;
    if (d.module_name === '@minecraft/server-ui') d.version = V.ui;
  }
  fs.writeFileSync(f, JSON.stringify(m, null, 2) + '\n');
}
{
  const f = path.join(BP, 'items/blueprint.json'), it = JSON.parse(fs.readFileSync(f, 'utf8'));
  it.format_version = V.itemFormat;
  if (variant === 'classic') {   // 1.20.x item format: icon as an object, no display_name component
    it['minecraft:item'].components['minecraft:icon'] = { texture: 'bb_blueprint' };
    delete it['minecraft:item'].components['minecraft:display_name'];
  }
  fs.writeFileSync(f, JSON.stringify(it, null, 2) + '\n');
}

// ---- zip (compressed): BP/ and RP/ in one .mcaddon
const out = path.join(root, 'dist', `Build-Blueprint-Bedrock-${V.label}.mcaddon`);
fs.rmSync(out, { force: true });
fs.renameSync(BP, path.join(OUT, 'Build Blueprint BP')); fs.renameSync(RP, path.join(OUT, 'Build Blueprint RP'));
execSync(`cd "${OUT}" && zip -q -r -9 "${out}" "Build Blueprint BP" "Build Blueprint RP"`);
const files = { length: Number(execSync(`unzip -Z1 "${out}" | wc -l`).toString().trim()) };
console.log(variant, list.length, 'builds (' + skipped + ' left out),', out, fs.statSync(out).size, 'bytes,', files.length, 'files');
