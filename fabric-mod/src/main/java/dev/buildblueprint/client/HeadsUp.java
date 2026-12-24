package dev.buildblueprint.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Short messages while you build: a wrong block that just went in, and the block in your hand running low. */
public final class HeadsUp {
    private HeadsUp() {}

    // ---- a wrong block ----
    private static final List<Mistakes.Mistake> fresh = new ArrayList<>();

    /** Called while counting: a spot that was empty a moment ago now has a different block in it. */
    static void wrong(long pos, String want, String have, String itemId) { if (fresh.size() < 8) fresh.add(Mistakes.make(pos, want, have, itemId, false)); }

    static void sayWrong(Minecraft mc) {
        if (fresh.isEmpty()) return;
        // only what you placed yourself: close by, and one or two at a time (not a wall someone else is filling in)
        Mistakes.Mistake near = null;
        if (Settings.wrongWarn && mc.player != null && fresh.size() <= 3) for (Mistakes.Mistake m : fresh) {
            BlockPos b = BlockPos.of(m.pos);
            double dx = b.getX() + 0.5 - mc.player.getX(), dy = b.getY() + 0.5 - mc.player.getY(), dz = b.getZ() + 0.5 - mc.player.getZ();
            if (dx * dx + dy * dy + dz * dz <= 49) near = m;
        }
        fresh.clear();
        if (near != null) Chat.bar("Wrong block: " + Mistakes.describe(near));
    }

    // ---- running low ----
    private static final int LOW = 5, AGAIN = 16;
    private static String said;
    private static int tick;

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("low blocks", () -> low(mc))); }

    private static void low(Minecraft mc) {
        if (++tick % 10 != 0 || !Settings.lowWarn || mc.player == null || Mc.screen() != null || mc.player.isCreative()) return;
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || !s.locked) { said = null; return; }
        ItemStack hand = mc.player.getMainHandItem();
        if (hand.isEmpty()) return;
        String id = BuiltInRegistries.ITEM.getKey(hand.getItem()).toString();
        Inventory inv = mc.player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) { ItemStack st = inv.getItem(i); if (!st.isEmpty() && st.getItem() == hand.getItem()) n += st.getCount(); }
        if (id.equals(said)) { if (n >= AGAIN) said = null; return; }
        if (n > LOW) return;
        for (Materials.Row r : Materials.rows()) if (r.id().equals(id) && r.left() > n) {
            said = id;
            Chat.bar("Only " + n + " " + r.name() + " left on you - the build needs " + r.left());
            return;
        }
    }
}
