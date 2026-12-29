// 1.1: stars, last used, sizes, the block list before you start, the guide, other dimensions, leaving
export default async ({ G, p, ok, part, S0, world, nether, ghosts, last, old }) => {
  await part('guide', async () => { const f = await G.menu(p, 'How it works', 'Build it', 'Back', 'Get the blocks', 'Close'); ok(f.t === 'Get the blocks', 'guide pages'); });
  await part('size filter', async () => {
    await G.menu(p, 'Pick a build', 'Fillers', 'Size: any', 'Size: small', 'Size: medium', 'Sort by: name', 'Sort by: fewest', null);
    const f = last(); ok(f.b.startsWith('60 ') && f.buttons[2].startsWith('Filler 119'), 'big ones, most blocks first: ' + f.b + ' ' + f.buttons[2]);
    await G.menu(p, 'Pick a build', 'Fillers', 'More >', 'More >', '< Back a page', null); ok(/page 2 of 3/.test(last().t), 'pages: ' + last().t);
  });
  await part('search', async () => { await G.menu(p, 'Pick a build', 'Search', { 'Type part': 'hut sam' }, 'Test Hut', null); ok(last().t === 'Build this?', 'search by name and builder'); });
  await part('blocks first', async () => {
    p.inv.addItem(new G.ItemStack('minecraft:stone', 15));
    await G.menu(p, 'Pick a build', 'Houses', 'Test Hut', 'Blocks it needs', 'Back', 'Star it', 'Back', 'Back', 'Starred', 'Test Hut', 'Put it in front');
    const f = G.log.find((x) => x.b && x.b.includes('You carry')); ok(/You carry §e15%%/.test(f.b) && f.b.includes('15/30'), 'have / need before starting: ' + f.b.slice(0, 90));
    await G.tick(5); const s = S0(); ok(s && s.id === 'bb:hut' && s.dim === 'minecraft:overworld' && !s.locked, 'in front of the player');
  });
  await part('place', async () => { await G.menu(p, 'Place it'); await G.tick(25); ok(old ? ghosts() === 0 : ghosts() === 30, 'ghosts of the first layer: ' + ghosts()); ok(p.bars.at(-1).includes('Next:'), 'hint line: ' + p.bars.at(-1)); });
  await part('nether', async () => {
    p.dimension = nether; await G.tick(25); ok(ghosts(nether) === 0 && ghosts() === 0, 'nothing in the Nether, ghosts put away'); ok(/is in the Overworld/.test(p.bars.at(-1)), 'says where the build is');
    p.dimension = world; await G.tick(25); ok(old || ghosts() === 30, 'ghosts back');
  });
  await part('leave and come back', async () => {
    G.players.splice(0, 1); G.world.afterEvents.playerLeave.fire({ playerId: p.id }); await G.tick(20); ok(ghosts() === 0, 'ghosts go when you leave: ' + ghosts());
    G.players.unshift(p); G.world.afterEvents.playerSpawn.fire({ player: p, initialSpawn: false }); await G.tick(25); ok(old || ghosts() === 30, 'and come back with you: ' + ghosts());
  });
  await part('last used', async () => { await G.menu(p, 'Pick another', 'Used lately', null); ok(last().buttons.some((b) => b.startsWith('* Test Hut')), 'used lately, with its star'); });
};
