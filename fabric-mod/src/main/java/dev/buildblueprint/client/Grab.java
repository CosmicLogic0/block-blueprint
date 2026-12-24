package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Session;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Carry the build (build menu > Grab): it follows the spot you look at, sitting on the ground there. Click to set it down.
 * The forward / back keys push it away or pull it closer, up / down lift it, and the turn key still turns it.
 */
public final class Grab {
    private Grab() {}

    private static final int REACH = 96;
    private static boolean active;
    private static int push, lift;

    public static boolean active() { return active; }

    static void init() {
        // START of the tick: the click that sets it down must not also break a block
        ClientTickEvents.START_CLIENT_TICK.register(mc -> Safe.run("carrying the build", () -> {
            if (!active) return;
            Session s = BuildBlueprintClient.SESSION;
            if (mc.player == null || mc.level == null || !s.loaded() || s.locked) { active = false; return; }
            if (Mc.screen() != null) return;
            boolean click = false;
            while (mc.options.keyAttack.consumeClick()) click = true;
            follow(mc, s);
            if (click) stop();
        }));
    }

    public static void start() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return;
        if (s.locked) { Chat.bar("Unlock the build first, then you can carry it"); return; }
        s.mark();
        active = true; push = 0; lift = 0;
        Chat.bar("Carrying the build: look where you want it, click to set it down");
    }

    public static void stop() {
        if (!active) return;
        active = false;
        SessionStore.dirty();
        Materials.refresh();
        Chat.bar("Set down. " + KeyNames.place + " = place it here, or keep moving it with the arrow keys");
    }

    /** The move keys while carrying: further, closer, higher, lower. */
    static void nudge(int away, int up) {
        push = Math.max(-64, Math.min(64, push + away));
        lift = Math.max(-128, Math.min(128, lift + up));
        Chat.bar((push == 0 ? "" : push > 0 ? push + " further  ·  " : -push + " closer  ·  ") + (lift == 0 ? "On the ground" : lift > 0 ? lift + " higher" : -lift + " lower"));
    }

    private static void follow(Minecraft mc, Session s) {
        Blueprint bp = s.blueprint();
        Vec3 eye = mc.player.getEyePosition(1f), dir = mc.player.getViewVector(1f);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int tx = 0, ty = 0, tz = 0;
        boolean hit = false;
        for (double d = 1; d <= REACH && !hit; d += 0.25) {
            int x = (int) Math.floor(eye.x + dir.x * d), y = (int) Math.floor(eye.y + dir.y * d), z = (int) Math.floor(eye.z + dir.z * d);
            var st = mc.level.getBlockState(p.set(x, y, z));
            if (st.isAir() || st.canBeReplaced()) continue;
            tx = x; ty = y; tz = z; hit = true;
        }
        if (hit) for (int up = 0; up < 24; up++) {   // looking at a wall or a hill side: on top of it
            var st = mc.level.getBlockState(p.set(tx, ty + 1, tz));
            if (st.isAir() || st.canBeReplaced()) break;
            ty++;
        }
        if (!hit) {   // the sky: a little way ahead, level with your feet
            tx = (int) Math.floor(eye.x + dir.x * 12); tz = (int) Math.floor(eye.z + dir.z * 12); ty = PlayerInfo.y() - 1;
        }
        int[] f = Session.forward(PlayerInfo.yaw());
        tx += f[0] * push; tz += f[1] * push;
        // the near edge on that spot, centred sideways, so a big build isn't dropped on top of you
        int ox = f[0] > 0 ? tx : f[0] < 0 ? tx - bp.sx + 1 : tx - bp.sx / 2, oz = f[1] > 0 ? tz : f[1] < 0 ? tz - bp.sz + 1 : tz - bp.sz / 2, oy = ty + 1 + lift;
        if (ox != s.ox || oy != s.oy || oz != s.oz) s.put(ox, oy, oz);
    }
}
