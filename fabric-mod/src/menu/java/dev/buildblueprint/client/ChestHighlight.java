package dev.buildblueprint.client;

import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Inside a chest (barrel, shulker box, any container): the slots that hold blocks your build still needs get a green
 * frame, so you can see straight away what to take out. Only the container's slots, not your own inventory.
 * Follows the "Chest finder" setting.
 */
public final class ChestHighlight {
    private ChestHighlight() {}

    private static boolean said;

    public static void init() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> Mc.afterScreenDraw(screen, (s, g) -> Safe.run("chest highlight", () -> draw(s, g))));
    }

    /** Item ids the build still needs more of than you carry. */
    private static Set<String> needed() {
        Set<String> out = new HashSet<>();
        for (Materials.Row r : Materials.rows()) if (r.missing() > 0) out.add(r.id());
        return out;
    }

    private static void draw(Screen s, GuiGraphicsExtractor g) {
        if (!(s instanceof AbstractContainerScreen<?> cs)) return;
        if (!said && "world".equals(System.getProperty("buildblueprint.uitest"))) { said = true; System.out.println("BBUITEST chest highlight hooked on " + s.getClass().getSimpleName()); }
        if (!BuildBlueprintClient.SESSION.loaded()) return;
        Safe.run("what goes in a chest", () -> contents(s, cs, g));
        if (!Settings.chestFinder) return;
        Set<String> need = needed();
        if (need.isEmpty()) return;
        int[] o = origin(cs);
        if (o == null) return;
        int n = 0;
        for (Slot sl : cs.getMenu().slots) {
            if (sl.container instanceof Inventory || !sl.hasItem()) continue;
            ItemStack st = sl.getItem();
            if (!need.contains(itemId(st))) continue;
            int x = o[0] + sl.x - 1, y = o[1] + sl.y - 1;
            g.fill(x, y, x + 18, y + 18, 0x3055FF55);
            g.fill(x, y, x + 18, y + 1, 0xFF55FF55); g.fill(x, y + 17, x + 18, y + 18, 0xFF55FF55);
            g.fill(x, y, x + 1, y + 18, 0xFF55FF55); g.fill(x + 17, y, x + 18, y + 18, 0xFF55FF55);
            n++;
        }
        if (n > 0) {
            var font = net.minecraft.client.Minecraft.getInstance().font;
            if (Chests.openAt() != null) takeButton(g, s, cs, o, font);
            String t = Tr.t(n == 1 ? "Build Blueprint: your build needs the block in green" : "Build Blueprint: your build needs the blocks in green");
            g.text(font, t, s.width / 2 - font.width(t) / 2, Math.max(2, o[1] - 12), 0xFF55FF55, true);
        }
    }

    /** A chest of the build that has things in it: a list next to it of what goes in, with a check mark on what's there. */
    private static void contents(Screen s, AbstractContainerScreen<?> cs, GuiGraphicsExtractor g) {
        var at = Chests.openAt();
        var ss = BuildBlueprintClient.SESSION;
        if (at == null || !ss.locked) return;
        var d = ss.blueprint().detailAt(at.getX() - ss.ox, at.getY() - ss.oy, at.getZ() - ss.oz);
        if (d == null || !dev.buildblueprint.core.Blueprint.Detail.ITEMS.equals(d.kind)) return;
        int[] o = origin(cs);
        if (o == null) return;
        int w = Math.min(130, Math.max(o[0], s.width - o[0] - 176) - 8);
        if (w < 60) return;   // no room next to the chest
        int x = o[0] - 8 >= w ? o[0] - w - 4 : o[0] + 180, y = Math.max(14, o[1]);
        java.util.Map<String, Integer> in = new java.util.HashMap<>();
        for (Slot sl : cs.getMenu().slots) if (!(sl.container instanceof Inventory) && sl.hasItem()) in.merge(itemId(sl.getItem()), sl.getItem().getCount(), Integer::sum);
        var font = net.minecraft.client.Minecraft.getInstance().font;
        int fit = Math.max(1, (s.height - y - 24) / 17), n = Math.min(fit, d.lines.length);
        UiKit.panel(g, x, y, w, 16 + n * 17 + (d.lines.length > n ? 11 : 0), UiKit.GOLD);
        g.text(font, UiKit.fit(font, "Goes in here", w - 8), x + 4, y + 4, UiKit.GOLD, true);
        for (int i = 0; i < n; i++) {   // each line: "12 minecraft:bread"
            int sp = d.lines[i].indexOf(' '), ly = y + 15 + i * 17, need = 1;
            String id = d.lines[i].substring(sp + 1);
            try { need = Integer.parseInt(d.lines[i].substring(0, Math.max(0, sp))); } catch (NumberFormatException ignored) {}
            int have = in.getOrDefault(id, 0);
            ItemStack st = Materials.stackFor(id);
            if (!st.isEmpty()) g.item(st, x + 3, ly);
            String c = have >= need ? "\u2714 " + need : have + "/" + need;
            g.text(font, UiKit.fit(font, st.isEmpty() ? PlayerInfo.pretty(id) : st.getHoverName().getString(), w - 28 - font.width(c)), x + 21, ly + 5, have >= need ? UiKit.DIM : UiKit.TEXT, false);
            g.text(font, c, x + w - 4 - font.width(c), ly + 5, have >= need ? UiKit.GREEN : UiKit.ORANGE, true);
        }
        if (d.lines.length > n) g.text(font, Tr.t("+" + (d.lines.length - n) + " more"), x + 4, y + 16 + n * 17, UiKit.MUTED, false);
    }

    private static boolean wasDown = true;
    private static Object downOn;

    /** "Take" on the chest's title line, on the right: takes the blocks in green. The title line has no slots, so the click does nothing else. */
    private static void takeButton(GuiGraphicsExtractor g, Screen s, AbstractContainerScreen<?> cs, int[] o, net.minecraft.client.gui.Font font) {
        String t = Tr.t(ChestTake.running() ? "Taking..." : "Take");
        int w = font.width(t) + 8, x = o[0] + 170 - w, y = o[1] + 4, h = 11;
        double[] m = Mc.mouse(s.width, s.height);
        double mx = m[0], my = m[1];
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h, down = m[2] > 0;
        g.fill(x, y, x + w, y + h, 0xFF14361A);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hov ? 0xFF3F9F4A : 0xFF2C7A36);
        g.text(font, t, x + 4, y + 2, 0xFFFFFFFF, true);
        if (downOn != s) { downOn = s; wasDown = true; }   // the click that opened the chest doesn't count
        if (down && !wasDown && hov) ChestTake.start(cs);
        wasDown = down;
    }

    private static String itemId(ItemStack st) { Item it = st.getItem(); return BuiltInRegistries.ITEM.getKey(it).toString(); }

    /** Where the container's picture starts on screen (its leftPos / topPos). */
    private static int[] origin(AbstractContainerScreen<?> cs) {
        Class<?> c = AbstractContainerScreen.class;
        try {   // Forge / NeoForge have public getters
            return new int[]{(Integer) c.getMethod("getGuiLeft").invoke(cs), (Integer) c.getMethod("getGuiTop").invoke(cs)};
        } catch (Throwable ignored) {}
        try {   // names are readable on Minecraft 26.x
            var l = c.getDeclaredField("leftPos"); var t = c.getDeclaredField("topPos");
            l.setAccessible(true); t.setAccessible(true);
            return new int[]{l.getInt(cs), t.getInt(cs)};
        } catch (Throwable ignored) {}
        // older Fabric (names scrambled): the picture is centred, so leftPos = (width - imageWidth) / 2 for some pair of int fields
        try {
            java.util.List<Integer> v = new java.util.ArrayList<>();
            for (var f : c.getDeclaredFields()) {
                if (f.getType() != int.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true); v.add(f.getInt(cs));
            }
            Integer left = null, top = null;
            for (int w : v) if (w >= 100 && w <= cs.width) for (int a : v) if (a == (cs.width - w) / 2) left = a;
            for (int h : v) if (h >= 100 && h <= cs.height) for (int a : v) if (a == (cs.height - h) / 2) top = a;
            if (left != null && top != null) return new int[]{left, top};
        } catch (Throwable ignored) {}
        return null;
    }
}
