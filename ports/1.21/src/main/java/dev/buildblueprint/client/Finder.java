package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.MaterialMap;
import dev.buildblueprint.core.Session;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * "Where's the next block?" on demand (the N key or /buildblueprint find): looks through the whole build, every layer and
 * however far away, for the nearest block that's still missing or wrong, and points the yellow box and line at it
 * until it's placed (or for a minute).
 */
public final class Finder {
    private Finder() {}

    private static BlockPos target;
    private static int targetIdx = -1;
    private static long until;

    /** True while the guide is pointing at a block you asked for. */
    public static boolean active() {
        if (target == null) return false;
        if (System.currentTimeMillis() > until || !BuildBlueprintClient.SESSION.loaded()) { target = null; return false; }
        byte st = Materials.statusAt(targetIdx);
        if (st == 2) { target = null; return false; }   // placed: done
        return true;
    }

    /** Finds the nearest missing or wrong block and points at it. */
    public static void find(Minecraft mc) {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || mc.player == null) { Chat.bar("Load a build first"); return; }
        if (!s.locked) { Chat.bar("Place the build first (" + KeyNames.place + "), then I can find the next block"); return; }
        Blueprint bp = s.blueprint();
        int vol = bp.sx * bp.sy * bp.sz;
        if (Materials.statusLength() != vol) { Materials.refresh(); }
        if (Materials.statusLength() != vol) { Chat.bar("Still checking the build - try again in a second"); return; }
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        int best = -1; double bd = 0; int count = 0;
        for (int i = 0; i < vol; i++) {
            byte st = Materials.statusAt(i);
            if (st != 1 && st != 3 && st != 4) continue;
            count++;
            int x = i % bp.sx, z = (i / bp.sx) % bp.sz, y = i / (bp.sx * bp.sz);
            double dx = s.ox + x + 0.5 - px, dy = s.oy + y - py, dz = s.oz + z + 0.5 - pz, d = dx * dx + dy * dy + dz * dz;
            if (best < 0 || d < bd) { best = i; bd = d; }
        }
        if (best < 0) { target = null; Chat.bar("Nothing left to place - every block is done"); return; }
        int x = best % bp.sx, z = (best / bp.sx) % bp.sz, y = best / (bp.sx * bp.sz);
        target = new BlockPos(s.ox + x, s.oy + y, s.oz + z);
        targetIdx = best;
        until = System.currentTimeMillis() + 60000;
        aim(mc);
        byte st = Materials.statusAt(best);
        String what = st == 1 ? "Nearest block to place" : st == 4 ? "Nearest block to turn the right way" : "Nearest wrong block";
        Chat.bar(what + ": " + Hint.name + " · " + Hint.where(mc.player) + "  (" + count + " left in the whole build)");
    }

    /** Points the yellow guide at the block you asked for. True when it did. */
    public static boolean aim(Minecraft mc) {
        if (!active() || mc.player == null) return false;
        Blueprint bp = BuildBlueprintClient.SESSION.blueprint();
        Session s = BuildBlueprintClient.SESSION;
        String st = bp.stateAt(target.getX() - s.ox, target.getY() - s.oy, target.getZ() - s.oz);
        Hint.pos = target;
        Hint.state = st;
        MaterialMap.Req r = st == null ? null : MaterialMap.of(st);
        Hint.icon = r == null ? net.minecraft.world.item.ItemStack.EMPTY : Materials.stackFor(r.itemId());
        Hint.name = Hint.icon.isEmpty() ? (st == null ? "" : PlayerInfo.pretty(MaterialMap.blockId(st))) : Hint.icon.getHoverName().getString();
        double dx = target.getX() + 0.5 - mc.player.getX(), dy = target.getY() + 0.5 - mc.player.getEyeY(), dz = target.getZ() + 0.5 - mc.player.getZ();
        Hint.dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        Hint.inHand = false;
        return true;
    }
}
