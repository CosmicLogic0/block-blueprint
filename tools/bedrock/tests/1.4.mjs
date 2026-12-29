// 1.4: layer views, jumping, finding what's missing, one kind of block, settings
export default async ({ G, p, ok, part, S0, last, old, ghosts, put, world }) => {
  await part('views', async () => {   // Home (the hut) is on layer 2 of 4: 17 + 17 + 30 above and at it, 30 below
    await G.menu(p, 'Layers and view', 'Show: this layer', null); await G.tick(60); ok(old || ghosts() === 17 + 17 + 30, 'this and the next 2: ' + ghosts());
    await G.menu(p, 'Layers and view', 'Show: this layer and', null); await G.tick(80); ok(old || ghosts() === 94, 'the whole build: ' + ghosts());
    const m = p.particles + G.dims['minecraft:overworld'].particles; await G.tick(20); ok(!old || G.dims['minecraft:overworld'].particles + p.particles - m > 100, 'markers for the whole build on the old API');
    await G.menu(p, 'Layers and view', 'Show: the whole', null); await G.tick(60); ok(old || ghosts() === 17, 'back to one: ' + ghosts());
  });
  await part('jump', async () => { p.location = { x: 200, y: 67, z: 0 }; await G.menu(p, 'Layers and view', 'I stand on'); await G.tick(25); ok(S0().layer === 3, 'layer I stand on: ' + S0().layer); await G.menu(p, 'Layers and view', 'First layer'); await G.tick(25); ok(S0().layer === 0 && p.msgs.at(-1).startsWith('Layer 1:'), 'first unfinished ' + p.msgs.at(-1));
    await G.menu(p, 'Layers and view', 'Nearest missing'); await G.tick(25); ok(S0().layer === 3, 'nearest: ' + S0().layer + ' ' + p.msgs.at(-1)); });
  await part('only one', async () => { await G.menu(p, 'Layers and view', 'Go to layer', { Layer: '2' }); await G.menu(p, 'Layers and view', 'Show only', 'Oak Log'); await G.tick(25); ok(old || ghosts() === 1, 'one log: ' + ghosts());
    const s = S0(); const at = [...world.m].find(([k, v]) => v.type.id === 'bb:g_oak_log'); if (at) { const [x, y, z] = at[0].split(',').map(Number); put(x, y, z, 'oak_log', { pillar_axis: 'y' }); await G.tick(25); ok(!S0().only && ghosts() === 16, 'then the rest again: ' + ghosts() + ' ' + S0().only); world.getBlock({ x, y, z }).setPermutation(G.BlockPermutation.resolve('minecraft:air')); }
    else { await G.menu(p, 'Layers and view', 'every block again'); ok(!S0().only, 'shown again'); } });
  await part('settings', async () => { await G.menu(p, 'Settings', old ? { 'line above': false, 'How far': 0 } : { 'Ghost blocks': false, 'line above': false, 'How far': 0 }); await G.tick(25); const n = p.bars.length; await G.tick(30); ok(p.bars.length === n, 'hint line off'); ok(ghosts() === 0 && p.getDynamicProperty('bb:range') === 16, 'no ghosts, 16 blocks');
    await G.menu(p, 'Settings', old ? { 'line above': true, 'How far': 1 } : { 'Ghost blocks': true, 'line above': true, 'How far': 1 }); await G.tick(25); ok(old || ghosts() === 17, 'ghosts on ' + ghosts()); });
  await part('finish a layer', async () => {   // placing the last block goes to the next layer
    p.mode = 'creative'; await G.menu(p, 'Auto-build...', 'Auto-build this layer'); await G.tick(40); p.mode = 'survival'; ok(S0().layer === 2 && (old || ghosts() === 17), 'next layer by itself: ' + S0().layer + ' ' + ghosts()); });
};
