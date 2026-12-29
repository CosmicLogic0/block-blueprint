// 1.5: chests are remembered, taking what's needed, the next block in your hand
export default async ({ G, p, ok, part, S0, last, old, put, world, real }) => {
  const chest = (x, y, z, items, size = 27, box) => { put(x, y, z, 'chest'); const c = box || new G.Container(size); (items || []).forEach(([n, k], i) => { c.setItem(i, new G.ItemStack('minecraft:' + n, k)); }); world.boxes.set(`${x},${y},${z}`, c); return c; };
  const open = async (x, y, z) => { const block = world.getBlock({ x, y, z }); if (old) { p.look = { x, y, z }; await G.tick(25); p.look = null; } else { G.world.afterEvents.playerInteractWithBlock.fire({ player: p, block }); await G.tick(5); } };
  const known = () => JSON.parse(p.getDynamicProperty('bb:chests') || '[]');
  await part('fresh', async () => { await G.menu(p, 'Change this', 'Remove this build'); await G.menu(p, 'Pick a build', 'Starred', 'Test Hut', 'Put it in front'); await G.menu(p, 'Move it...', 'exact', { 'X:': '300', 'Y (': '64', 'Z:': '0' }); await G.menu(p, 'Place it'); p.location = { x: 302.5, y: 65, z: 2.5 }; for (let i = 0; i < 36; i++) p.inv.setItem(i, undefined); await G.tick(20); });
  await part('remember', async () => {
    chest(308, 64, 0, [['stone', 64], ['dirt', 64], ['oak_planks', 20]]); await open(308, 64, 0); ok(known().length === 1 && known()[0].c['minecraft:stone'] === 64, 'one chest known: ' + JSON.stringify(known()));
    const big = chest(306, 64, 3, [['oak_planks', 64], ['stone', 5]], 54); chest(306, 64, 4, null, 54, big); await open(306, 64, 3); await open(306, 64, 4); ok(known().length === 2, 'a double chest counts once: ' + known().length);
    chest(340, 64, 0, [['oak_slab', 64]]); await open(340, 64, 0); ok(known().length === 3, 'a far one too');
    await G.menu(p, 'Blocks this layer', 'OK'); ok(last().b.includes('(+69 in chests)'), 'the list knows: ' + last().b); });
  await part('take', async () => {
    await G.menu(p, 'Chests...', 'Take what this layer'); const n = () => { let s = 0; for (let i = 0; i < 36; i++) { const it = p.inv.getItem(i); if (it) s += it.typeId === 'minecraft:stone' ? it.amount : 0; } return s; };
    ok(n() >= 30 && n() <= 69, 'took stone for the layer: ' + n() + ' ' + p.msgs.at(-1)); ok(!known().every((c) => c.c['minecraft:stone']), 'chest counts follow');
    await G.menu(p, 'Chests...', 'Take what this layer'); ok(p.msgs.at(-1).startsWith('Nothing in the chests'), 'enough is enough');
    await G.menu(p, 'Chests...', 'Take what the whole'); ok(/Took \d+/.test(p.msgs.at(-1)), 'whole build ' + p.msgs.at(-1)); ok(world.boxes.get('308,64,0').getItem(1).amount === 64, 'dirt stays in the chest'); ok(world.boxes.get('340,64,0').getItem(0).amount === 64, 'a chest too far away is left alone');
    await G.menu(p, 'Chests...', 'Where is', 'Close'); ok(last().b.includes('Oak Slab§r: 64 in chests, nearest 340, 64, 0'), 'where: ' + last().b); });
  await part('hand', async () => {
    for (let i = 0; i < 36; i++) p.inv.setItem(i, undefined); p.inv.setItem(0, new G.ItemStack('minecraft:stone', 1)); p.inv.setItem(20, new G.ItemStack('minecraft:stone', 10)); await G.tick(25);
    p.inv.setItem(0, undefined); await G.tick(12); ok(p.inv.getItem(0) && p.inv.getItem(0).amount === 10 && !p.inv.getItem(20), 'more of the same block');
    p.inv.setItem(0, undefined); p.inv.setItem(5, new G.ItemStack('minecraft:dirt', 10)); await G.tick(12); ok(!p.inv.getItem(0), 'not a block the layer does not need');
    p.inv.setItem(3, new G.ItemStack('minecraft:diamond', 1)); p.selectedSlotIndex = 3; p.selectedSlot = 3; await G.tick(12); p.inv.setItem(3, undefined); p.inv.setItem(9, new G.ItemStack('minecraft:stone', 3)); await G.tick(12); ok(!p.inv.getItem(3), 'only when a block of the build ran out');
    if (old) delete p.selectedSlotIndex; });
  await part('gone', async () => { world.getBlock({ x: 308, y: 64, z: 0 }).setPermutation(G.BlockPermutation.resolve('minecraft:air')); world.boxes.delete('308,64,0'); await G.menu(p, 'Chests...', null); ok(known().length === 2, 'a broken chest is forgotten'); await G.menu(p, 'Chests...', 'Forget all'); ok(known().length === 0, 'forget all'); });
};
