// 1.2: grab, move by blocks, exact coordinates, onto the ground, flip, undo and redo
export default async ({ G, p, ok, part, S0, put, last, old, ghosts, real }) => {
  const item = new G.ItemStack('bb:blueprint');
  await part('start', async () => { await G.menu(p, 'Change this', 'Remove this build'); await G.menu(p, 'Pick a build', 'Starred', 'Test Hut', 'Put it in front'); await G.tick(4); });
  const at = () => { const s = S0(); return [s.ox, s.oy, s.oz].join(); };
  await part('coordinates', async () => { await G.menu(p, 'Move it...', 'exact', { 'X:': '100', 'Y (': '70', 'Z:': '-20' }); ok(at() === '100,70,-20', 'exact spot ' + at());
    await G.menu(p, 'Move it...', 'exact', { 'X:': 'abc' }); ok(at() === '100,70,-20' && p.msgs.at(-1).includes('three numbers'), 'wrong numbers are refused'); });
  await part('by blocks', async () => { p.rot.y = 0; await G.menu(p, 'Move it...', 'By a number', { Forward: '5', Right: '3', Up: '-2' }); ok(at() === '97,68,-15', 'forward 5 (south), right 3 (west), down 2: ' + at());
    await G.menu(p, 'Move it...', 'Undo', 'Undo', 'Redo', 'Redo', null); ok(at() === '97,68,-15', 'undo twice, redo twice ' + at()); await G.menu(p, 'Move it...', 'Undo', null); ok(at() === '100,70,-20', 'undo ' + at()); });
  await part('ground', async () => { for (let x = 95; x < 110; x++) for (let z = -25; z < -10; z++) put(x, 63, z, 'dirt'); await G.menu(p, 'Move it...', 'Onto', null); ok(at() === '100,64,-20', 'onto the ground ' + at()); });
  await part('grab', async () => {
    p.look = { x: 104, y: 63, z: -14 }; p.lookFace = 'Up'; await G.menu(p, 'Grab it'); await G.tick(8);
    G.world.afterEvents.itemUse.fire({ source: p, itemStack: item }); await G.tick(4); ok(S0().oy === 64, 'on top of the block'); const s = S0(), w = s.turns % 2 ? 6 : 5, d = s.turns % 2 ? 5 : 6;
    ok(s.ox === 104 - Math.floor(w / 2) && s.oz === -14 - Math.floor(d / 2), 'middle on the spot: ' + at() + ' turns ' + s.turns);
    await G.menu(p, 'Grab it'); await G.tick(8); p.isSneaking = true; G.world.afterEvents.itemUse.fire({ source: p, itemStack: item }); await G.tick(4); p.isSneaking = false; G.world.afterEvents.itemUse.fire({ source: p, itemStack: item }); await G.tick(4);
    ok(S0().turns === (s.turns + 1) % 4, 'sneak + use turns it');
  });
  await part('flip', async () => {
    await G.menu(p, 'Flip it (mirror', null); ok(S0().flip === true, 'flipped'); await G.menu(p, 'Place it'); p.mode = 'creative'; const n = real(); await G.menu(p, 'Auto-build...', 'Auto-build everything'); await G.tick(40); p.mode = 'survival';
    ok(real() - n === 94, 'auto-build of a flipped build: ' + (real() - n)); await G.tick(30); ok(p.msgs.some((m) => m.includes('Build complete')), 'the flipped build counts as complete');
    p.mode = 'creative'; await G.menu(p, 'Auto-build...', 'Undo auto'); await G.tick(30); p.mode = 'survival'; ok(real() === n, 'undo auto-build ' + (real() - n)); ok(!p.msgs.at(-1).includes('fail'), 'ok');
  });
  await part('sneak list', async () => { p.isSneaking = true; await G.menu(p, 'OK'); p.isSneaking = false; ok(/^Layer \d+ needs/.test(last().t), 'sneak + use shows what the layer needs: ' + last().t); });
};
