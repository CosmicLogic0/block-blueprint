package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.BlockDetails;
import dev.buildblueprint.core.Session;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Sign text, chest contents and banner patterns from the schematic: look at the sign / chest / banner (its ghost or
 * the placed block) and the action bar says what it should say or hold.
 */
public final class Details {
    private Details() {}

    private static String last;
    private static long lastAt;
    private static int tick;

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("block details", () -> tick(mc))); }

    private static void tick(Minecraft mc) {
        if (++tick % 4 != 0) return;
        Session s = BuildBlueprintClient.SESSION;
        if (mc.player == null || mc.level == null || Mc.screen() != null || !s.loaded() || !s.visible) { last = null; return; }
        Blueprint bp = s.blueprint();
        if (bp.details.isEmpty()) return;
        BlockPos pos = null;
        GhostPick.Target t = GhostPick.look(mc);
        if (t != null) pos = t.pos();
        else if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) pos = ((BlockHitResult) mc.hitResult).getBlockPos();
        Blueprint.Detail d = pos == null ? null : bp.detailAt(pos.getX() - s.ox, pos.getY() - s.oy, pos.getZ() - s.oz);
        if (d == null) { last = null; return; }
        String text = BlockDetails.summary(d);
        long now = System.currentTimeMillis();
        if (!text.equals(last) || now - lastAt > 2000) { Chat.bar(text); last = text; lastAt = now; }
    }
}
