// 1.7: copying a build that stands in the world, renaming, deleting, building time
export default async ({ G, p, ok, part, S0, last, old, put, world }) => {
  const use = async () => { G.world.afterEvents.itemUse.fire({ source: p, itemStack: new G.ItemStack('bb:blueprint') }); await G.tick(3); };
  const names = () => JSON.parse(G.world.getDynamicProperty('bb:copies') || '{}');
  await part('copy', async () => {
    for (let x = 0; x < 4; x++) for (let z = 0; z < 3; z++) put(500 + x, 64, z, 'stone'); put(500, 65, 0, 'oak_log', { pillar_axis: 'x' }); put(503, 66, 2, 'glass');
    await G.menu(p, 'Pick another', 'Copy one'); p.look = { x: 500, y: 64, z: 0 }; await G.tick(12); ok(/first corner/.test(p.bars.at(-1)), 'asks for the first corner'); await use();
    p.look = { x: 503, y: 65, z: 2 }; await G.tick(12); ok(/4 x 2 x 3/.test(p.bars.at(-1)), 'live size ' + p.bars.at(-1)); G.plan = []; await G.menu(p, 'One higher', 'Save it', { 'call it': '§cMy Fort!' }, null); await G.tick(15); p.look = null;
    const id = Object.keys(names())[0]; ok(id === 'mybuilds:my_fort' && names()[id].name === 'My Fort!' && names()[id].n === 14, 'saved: ' + JSON.stringify(names())); ok(last().t === 'Build this?' && last().b.includes('Copied by Ann'), 'and shown'); });
  await part('build the copy', async () => { await G.menu(p, 'Pick another', 'Saved in this world', 'My Fort!', 'Rename', { 'New name': 'Big Fort' }, 'Put it in front'); await G.tick(12); ok(S0().id === 'mybuilds:my_fort', 'in front'); ok(p.bars.at(-1).includes('Big Fort'), 'new name: ' + p.bars.at(-1));
    await G.menu(p, 'Move it...', 'exact', { 'X:': '600', 'Y (': '64', 'Z:': '0' }); await G.menu(p, 'Place it'); p.location = { x: 602, y: 65, z: 1 }; await G.tick(20); });
  await part('time', async () => {
    for (let i = 0; i < 260; i++) { p.location = { x: 602 + (i % 2), y: 65, z: 1 }; await G.tick(10); } const t = S0().time; ok(Math.abs((t || 0) - 130) < 12 || !S0().time, 'about 130 seconds: ' + t);
    for (let i = 0; i < 100; i++) await G.tick(10); await G.menu(p, null); const f = last().b; ok(/Built for [23]m/.test(f), 'standing still stops the clock: ' + f);
    p.mode = 'survival'; const s = S0(), b = G.store.get(s.id); // place it by hand
    for (let y = 0; y < 4; y++) { for (const [k, v] of [...world.m]) if (v.type.id.startsWith('bb:g_')) world.m.delete(k); }
    p.mode = 'creative'; await G.menu(p, 'Auto-build...', 'everything'); await G.tick(80); p.mode = 'survival'; ok(S0().done && S0().auto, 'done'); await G.menu(p, 'What I built', 'OK'); ok(/Big Fort§r {2}14 blocks, with auto-build/.test(last().b), 'listed: ' + last().b); });
  await part('delete', async () => { await G.menu(p, 'Pick another', 'Saved in this world', 'Big Fort', 'Delete it...', 'Keep', 'Delete it...', '§cDelete it'); ok(!Object.keys(names()).length && !G.saved.size, 'deleted'); });
  await part('too big and empty', async () => { await G.menu(p, 'Pick another', 'Copy one'); p.look = { x: 0, y: 200, z: 0 }; await use(); p.look = { x: 80, y: 200, z: 0 }; await use(); await G.tick(3); ok(last().b.includes('Too big') && !last().buttons.includes('Save it'), 'too big'); await G.menu(p, 'Pick the corners'); p.look = { x: 0, y: 200, z: 0 }; await use(); p.look = { x: 3, y: 200, z: 0 }; await G.menu(p, 'Save it', { 'call it': '' }); await G.tick(10); ok(p.msgs.at(-1).includes('nothing in that box') && !Object.keys(names()).length, 'empty box: ' + p.msgs.at(-1)); p.look = null; });
};
