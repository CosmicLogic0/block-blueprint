package dev.buildblueprint.client;

import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The Take button inside a chest: moves the blocks your build still needs into your inventory. It does what you would do
 * by hand - shift-click one stack at a time, with a short pause - and stops when you have enough or you're full.
 */
public final class ChestTake {
    private ChestTake() {}

    private static Object screen;                       // the chest it's working on, null = not working
    private static Map<String, Integer> need;
    private static int wait, moved, lastSlot = -1, lastCount;

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("take from chest", () -> tick(mc))); }

    public static boolean running() { return screen != null; }

    /** What the build still needs more of than you carry. */
    static Map<String, Integer> missing() {
        Map<String, Integer> out = new HashMap<>();
        for (Materials.Row r : Materials.rows()) if (r.missing() > 0) out.put(r.id(), r.missing());
        return out;
    }

    public static void start(AbstractContainerScreen<?> cs) {
        if (screen != null) return;
        Materials.refresh();
        need = missing(); screen = cs; wait = 0; moved = 0; lastSlot = -1;
    }

    private static void tick(Minecraft mc) {
        if (screen == null) return;
        if (Mc.screen() != screen || mc.player == null || mc.gameMode == null || !(screen instanceof AbstractContainerScreen<?>)) { screen = null; return; }
        if (wait-- > 0) return;
        AbstractContainerScreen<?> cs = (AbstractContainerScreen<?>) screen;
        if (lastSlot >= 0) {   // did the last stack move?
            int left = cs.getMenu().slots.get(lastSlot).getItem().getCount();
            moved += Math.max(0, lastCount - left);
            if (left > 0) { done(true); return; }
            lastSlot = -1;
        }
        for (int i = 0; i < cs.getMenu().slots.size(); i++) {
            Slot sl = cs.getMenu().slots.get(i);
            if (sl.container instanceof Inventory || !sl.hasItem()) continue;
            ItemStack st = sl.getItem();
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
            int n = need.getOrDefault(id, 0);
            if (n <= 0) continue;
            need.put(id, n - st.getCount());
            lastSlot = i; lastCount = st.getCount();
            mc.gameMode.handleContainerInput(cs.getMenu().containerId, i, 0, ContainerInput.QUICK_MOVE, mc.player);
            wait = 3;
            return;
        }
        done(false);
    }

    private static void done(boolean full) {
        screen = null;
        Materials.refresh();
        Chat.bar(full ? "Took " + moved + " blocks - your inventory is full" : moved == 0 ? "Nothing here the build needs" : "Took " + moved + " blocks for your build");
    }
}
