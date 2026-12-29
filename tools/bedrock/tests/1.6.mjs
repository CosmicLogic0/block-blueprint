// 1.6: swapping blocks: a whole wood, a stone, one block, leaving one out, undo
export default async ({ G, p, ok, part, S0, last, old, put, world, ghosts }) => {
  const kinds = () => { const m = {}; for (const v of world.m.values()) { const n = v.type.id; if (n.startsWith('bb:g_')) m[n.slice(5)] = (m[n.slice(5)] || 0) + 1; } return m; };
  const need = async () => { await G.menu(p, 'Gather run', null); return Object.fromEntries(last().fields.map((f) => [f.label.split(':')[0], f.label.split(': ')[1].split(' §')[0]])); };
  await part('start', async () => { await G.menu(p, 'Change this', 'Remove this build'); await G.menu(p, 'Pick a build', 'Starred', 'Test Hut', 'Put it in front'); await G.menu(p, 'Move it...', 'exact', { 'X:': '400', 'Y (': '64', 'Z:': '0' }); await G.menu(p, 'Place it'); p.location = { x: 402.5, y: 65, z: 2.5 }; for (let i = 0; i < 36; i++) p.inv.setItem(i, undefined); await G.tick(20); });
  await part('wood', async () => {
    await G.menu(p, 'Change this', 'Swap blocks', 'Change a wood', 'Spruce'); const n = await need(); ok(n['Spruce Planks'] && n['Spruce Stairs'] && n['Spruce Log'] === '2' && !n['Oak Planks'], 'all of the wood: ' + JSON.stringify(n));
    ok(p.msgs.at(-2).includes('Changed 64 blocks') || p.msgs.some((m) => m.includes('Changed 64 blocks')), 'says how many: ' + p.msgs.at(-2)); });
  await part('stone', async () => {
    await G.menu(p, 'Change this', 'Swap blocks', 'Change a stone', 'Cobblestone'); await G.tick(25); ok(old || kinds().cobblestone === 30, 'the floor: ' + JSON.stringify(kinds())); });
  await part('build it', async () => { p.mode = 'creative'; await G.menu(p, 'Auto-build...', 'Auto-build everything'); await G.tick(60); p.mode = 'survival';
    const b = world.getBlock({ x: 400, y: 67, z: 2 }).permutation; ok(b.type.id === 'minecraft:spruce_stairs' || S0().turns, 'spruce stairs: ' + b.type.id); ok([...world.m.values()].filter((v) => v.type.id === 'minecraft:spruce_stairs').every((v) => 'weirdo_direction' in v.st) , 'stairs keep their way'); ok(S0().done, 'complete with the swapped blocks');
    p.mode = 'creative'; await G.menu(p, 'Auto-build...', 'Undo auto'); await G.tick(60); p.mode = 'survival'; });
  await part('one', async () => {
    await G.menu(p, 'Change this', 'Swap blocks', 'Change one', 'Cobblestone', 'Type a name', { 'Type part': 'red wo' }, 'Red Wool'); let n = await need(); ok(n['Red Wool'] === '30' && !n.Cobblestone, 'by name ' + JSON.stringify(n));
    p.inv.setItem(0, new G.ItemStack('minecraft:glass', 3)); p.selectedSlotIndex = 0; if (old) { delete p.selectedSlotIndex; p.selectedSlot = 0; } await G.menu(p, 'Change this', 'Swap blocks', 'Change one', 'Spruce Planks', 'Glass\n§8the block in your hand'); n = await need(); ok(n.Glass, 'the block in the hand ' + JSON.stringify(n));
    await G.menu(p, 'Change this', 'Swap blocks', 'Change one', 'Spruce Slab', 'Leave it out'); n = await need(); ok(!n['Spruce Slab'] && !n['Oak Slab'], 'left out ' + JSON.stringify(n));
    await G.menu(p, 'Change this', 'Swap blocks', 'Undo the last', null); n = await need(); ok(n['Spruce Slab'] === '18', 'undo ' + JSON.stringify(n));
    await G.menu(p, 'Change this', 'Swap blocks', 'Change a color', 'White'); await G.menu(p, 'Change this', 'Swap blocks', 'Undo the last', null); });
  await part('kept', async () => { const sw = JSON.stringify(S0().swaps); G.players.splice(0, 1); G.world.afterEvents.playerLeave.fire({ playerId: p.id }); await G.tick(5); G.players.unshift(p); G.world.afterEvents.playerSpawn.fire({ player: p, initialSpawn: false }); await G.tick(20); ok(JSON.stringify(S0().swaps) === sw && sw.length > 20, 'kept after leaving');
    await G.menu(p, 'Change this', 'Another copy'); await G.tick(10); ok(JSON.stringify(S0().swaps) === sw, 'a copy has the same swaps'); await G.menu(p, 'Builds here', 'Test Hut\n§80', 'Go on').catch((e) => ok(false, String(e))); await G.menu(p, 'Change this', 'Swap blocks', 'Put every'); const n = await need(); ok(n.Stone && n['Oak Planks'] && !n.Glass, 'all back ' + JSON.stringify(n)); });
};
