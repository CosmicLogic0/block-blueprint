// 1.3: more than one build in a world, copies, names
export default async ({ G, p, ok, part, S0, last, old, ghosts }) => {
  const list = () => JSON.parse(p.getDynamicProperty('bb:parked') || '[]');
  await part('second build', async () => {
    await G.menu(p, 'Change this', 'Remove this build'); await G.menu(p, 'Pick a build', 'Starred', 'Test Hut', 'Put it in front'); await G.menu(p, 'Move it...', 'exact', { 'X:': '200', 'Y (': '64', 'Z:': '0' }); await G.menu(p, 'Place it'); await G.tick(25);
    p.location = { x: 200, y: 64, z: 0 }; await G.menu(p, 'Layer up'); await G.tick(25); ok(old || ghosts() === 17, 'layer 2 ghosts ' + ghosts());
    await G.menu(p, 'Change this', 'Give it a name', { Name: 'Home' }, null); ok(S0().label === 'Home', 'named');
    await G.menu(p, 'Pick another', 'Towers', 'Pole', 'Put it in front'); await G.tick(12); ok(list().length === 1 && list()[0].layer === 1 && S0().id === 'bb:pole', 'the first one waits'); ok(ghosts() === 0, 'its ghosts are put away');
    await G.menu(p, 'Place it'); await G.tick(25);
  });
  await part('switch', async () => { await G.menu(p, 'Builds here (2)', 'Home', 'Go on with'); await G.tick(25); ok(S0().label === 'Home' && S0().layer === 1 && list().length === 1 && list()[0].id === 'bb:pole', 'back on the first one, on its layer'); ok(old || ghosts() === 17, 'with its ghosts ' + ghosts()); });
  await part('copy', async () => { await G.menu(p, 'Change this', 'Another copy'); await G.tick(12); ok(S0().id === 'bb:hut' && !S0().locked && list().length === 2, 'another copy'); await G.menu(p, 'Pick another', 'Towers', 'Pole', 'Put it in front'); await G.tick(6); ok(list().length === 2, 'a build that was never placed is not kept: ' + list().length); });
  await part('name and remove', async () => { await G.menu(p, 'Builds here (3)', 'Pole\n§80%', 'Give it a name', { Name: '§cTower' }, 'Tower', 'Take it off', null); ok(list().length === 1 && list()[0].label === 'Home', 'off the list'); });
  await part('restart', async () => { G.players.splice(0, 1); G.world.afterEvents.playerLeave.fire({ playerId: p.id }); await G.tick(5); G.players.unshift(p); G.world.afterEvents.playerSpawn.fire({ player: p, initialSpawn: false }); await G.tick(5); await G.menu(p, 'Builds here', 'Home', 'Go on with'); await G.tick(25); ok(S0().label === 'Home' && /Layer 2\/4/.test(p.bars.at(-1)), 'kept after leaving: ' + p.bars.at(-1)); });
};
