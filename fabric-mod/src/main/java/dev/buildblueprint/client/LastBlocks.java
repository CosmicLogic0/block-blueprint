package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Session;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;

/**
 * The last few blocks of a placed build are the hardest to find, so once only a handful are left a column of
 * sparkles rises from each one (you can see it from across the build), and the bar says where the nearest one is.
 */
public final class LastBlocks {
    private LastBlocks() {}

    public static final int MAX = 32;
    private static final List<BlockPos> left = new ArrayList<>();
    private static int tick, lastCount = -1;
    private static long lastBar;
    private static int saidCount = -1;

    /** Where the last blocks still go (empty when more than MAX are left). */
    public static List<BlockPos> left() { return left; }

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("last blocks", () -> tick(mc))); }

    private static void tick(Minecraft mc) {
        Session s = BuildBlueprintClient.SESSION;
        if (mc.player == null || mc.level == null || !s.loaded() || !s.locked || !s.visible || !Settings.sparkles) { left.clear(); lastCount = -1; return; }
        Blueprint bp = s.blueprint();
        if (++tick % 20 == 0) find(s, bp);
        if (left.isEmpty()) return;
        // sparkles: a few each tick, rising from every block that's left
        for (int i = 0; i < left.size(); i++) {
            if ((tick + i) % 3 != 0) continue;
            BlockPos p = left.get(i);
            double h = (tick * 7 + i * 13) % 40 / 4.0;
            mc.level.addParticle(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 0.5 + h, p.getZ() + 0.5, 0, 0.04, 0);
        }
        long now = System.currentTimeMillis();
        if (Mc.screen() == null && (left.size() != saidCount || now - lastBar > 30000)) {
            lastBar = now; saidCount = left.size();
            BlockPos near = null; double best = Double.MAX_VALUE;
            for (BlockPos p : left) { double dx = p.getX() + 0.5 - mc.player.getX(), dy = p.getY() - mc.player.getY(), dz = p.getZ() + 0.5 - mc.player.getZ(), d = dx * dx + dy * dy + dz * dz; if (d < best) { best = d; near = p; } }
            BlockPos keep = Hint.pos;
            Hint.pos = near;
            String where = Hint.where(mc.player);
            Hint.pos = keep;
            Chat.bar((left.size() == 1 ? "Last block" : left.size() + " blocks left") + ": follow the sparkles  ·  nearest: " + where);
        }
    }

    private static void find(Session s, Blueprint bp) {
        left.clear();
        int vol = bp.sx * bp.sy * bp.sz;
        if (Materials.statusLength() != vol) return;
        int n = 0, max = Math.min(MAX, Math.max(3, Materials.totalBlocks() / 4));   // a tiny build doesn't sparkle from the first block
        for (int i = 0; i < vol; i++) {
            byte st = Materials.statusAt(i);
            if (st == 1 || st == 3 || st == 4) { if (++n > max) { left.clear(); lastCount = n; return; } left.add(posOf(s, bp, i)); }
        }
        if (n > 0 && lastCount > max) Chat.bar("Only " + n + " blocks left - look for the sparkles");
        lastCount = n;
    }

    private static BlockPos posOf(Session s, Blueprint bp, int i) {
        int x = i % bp.sx, z = (i / bp.sx) % bp.sz, y = i / (bp.sx * bp.sz);
        return new BlockPos(s.ox + x, s.oy + y, s.oz + z);
    }
}
