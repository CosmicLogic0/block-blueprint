package dev.buildblueprint.client;

import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * The corner panel while a blueprint is loaded: build name, overall progress, current layer progress,
 * and the blocks still needed (for the current layer or the whole build, see Settings). Position, size and
 * contents are set in the Build Blueprint settings menu.
 */
public final class HudModule {
    private HudModule() {}

    private static final int W = 168;

    public static void init() {
        Mc.hud(Identifier.fromNamespaceAndPath("buildblueprint", "materials"), g -> Safe.run("the corner list", () -> {
            Minecraft mc = Minecraft.getInstance();
            var s = BuildBlueprintClient.SESSION;
            UiKit.sync();
            if (mc.player != null && Copier.active && Mc.screen() == null) { copyPanel(g, mc); return; }
            if (mc.player != null && Mc.screen() == null && Stats.completeAt > 0 && System.currentTimeMillis() - Stats.completeAt < 9000) doneCard(g, mc);
            if (mc.player != null && Mc.screen() == null && Settings.hudShow && !s.loaded()) { SyncClient.Other o = SyncClient.near(mc); if (o != null) nearCard(g, mc, o); }
            if (!Settings.hudShow || !s.loaded() || !s.visible || mc.player == null) return;
            if (Mc.screen() instanceof MaterialsScreen || Mc.screen() instanceof SavedBuildsScreen || Mc.screen() instanceof SettingsScreen || Mc.screen() instanceof HudMoveScreen) return;
            float sc = Settings.hudScale / 100f;
            g.pose().pushMatrix();
            g.pose().scale(sc, sc);
            int[] at = spot(g.guiWidth(), g.guiHeight());
            int bottom = draw(g, mc, at[0], at[1]);
            lastH = bottom - at[1];
            if (Settings.layerMap) layerMap(g, mc, at[0], bottom + 8);
            g.pose().popMatrix();
        }));
    }

    private static int lastH = 120;   // how tall the list was, to keep all of it on screen
    static int boxW() { return W + 6; }
    static int boxH() { return lastH + 3; }

    /** Where the list goes, in its own (scaled) pixels: a corner, or where it was dragged to. */
    static int[] spot(int guiW, int guiH) {
        float sc = Settings.hudScale / 100f;
        int sw = (int) (guiW / sc), sh = (int) (guiH / sc);
        if (Settings.hudX < 0) return new int[]{Settings.hudRight ? sw - W - 4 : 4, 4};
        return new int[]{4 + Math.max(0, sw - W - 8) * Settings.hudX / 1000, 4 + Math.max(0, sh - lastH - 8) * Settings.hudY / 1000};
    }

    /** Standing at another player's shared build (and no build of your own loaded): who is building what, and how to join. */
    private static void nearCard(GuiGraphicsExtractor g, Minecraft mc, SyncClient.Other o) {
        var font = mc.font;
        String l1 = Tr.t(o.owner + " is building \"" + o.name + "\" here"), l2 = Tr.t("Menu > Build with friends to join");
        int w = Math.max(font.width(l1), font.width(l2)) + 4;
        UiKit.panel(g, 3, 3, w + 6, 30, UiKit.CYAN);
        g.text(font, l1, 6, 6, UiKit.CYAN, true);
        g.text(font, l2, 6, 18, UiKit.MUTED, true);
    }

    /** While copying a build: box size, block count and the keys. */
    private static void copyPanel(GuiGraphicsExtractor g, Minecraft mc) {
        var font = mc.font;
        int x = 6, y = 6, w = 200;
        String[][] keys = {{"Arrows", "grow the box that way"}, {"Alt + arrows", "shrink it"}, {"Ctrl + Up/Down", "top / bottom"},
                {"Page Down", "stretch to where you look"}, {"Shift", "5 blocks at a time"}, {"Insert", "save it"}, {"Delete", "cancel"}};
        int h = 34 + keys.length * 12;
        UiKit.panel(g, x - 3, y - 3, w + 6, h + 3, UiKit.CYAN);
        g.text(font, Tr.t("Copying a build"), x, y, UiKit.CYAN, true);
        int[] s = Copier.size();
        g.text(font, Tr.t(s[0] + " x " + s[1] + " x " + s[2] + " box"), x, y + 12, UiKit.WHITE, true);
        int c = Copier.count();
        String cnt = c == -1 ? "counting..." : c == -2 ? "big box" : c + " blocks";
        g.text(font, Tr.t(cnt), x + w - font.width(Tr.t(cnt)), y + 12, 0xFFAAFFAA, true);
        g.text(font, Tr.t("Make the box as big as your build"), x, y + 22, UiKit.MUTED, false);
        for (int i = 0; i < keys.length; i++) UiKit.key(g, font, x, y + 36 + i * 12, keys[i][0], keys[i][1]);
    }

    private static void bar(GuiGraphicsExtractor g, Minecraft mc, int x, int y, int w, int done, int total, int col, String label) {
        var font = mc.font;
        total = Math.max(1, total);
        g.fill(x - 1, y - 1, x + w + 1, y + 10, 0xFF000000);
        g.fill(x, y, x + w, y + 9, 0xFF2B2B2B);
        int f = (int) Math.round(w * (done / (double) total));
        g.fill(x, y, x + f, y + 9, col);
        if (f > 0) g.fill(x, y, x + f, y + 2, 0x50FFFFFF);
        String t = label + "  " + (int) Math.floor(100.0 * done / total) + "%";
        g.text(font, Tr.t(t), x + w / 2 - font.width(Tr.t(t)) / 2, y + 1, 0xFFFFFFFF, true);
    }

    private static final String[] ARROWS = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};
    private static final int FAR = 32;   // blocks from the edge of the build before the arrow shows
    private static int arrowAt = 0;

    /** How far (blocks) you are from the closest edge of the build, or -1 when you're near it; sets which arrow points at it. */
    private static int farAway(Minecraft mc) {
        var s = BuildBlueprintClient.SESSION;
        if (mc.player == null || !s.loaded()) return -1;
        var bp = s.blueprint();
        double px = mc.player.getX(), pz = mc.player.getZ();
        double tx = Math.max(s.ox, Math.min(s.ox + bp.sx, px)), tz = Math.max(s.oz, Math.min(s.oz + bp.sz, pz));
        double dx = tx - px, dz = tz - pz, dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < FAR) return -1;
        double cx = s.ox + bp.sx / 2.0 - px, cz = s.oz + bp.sz / 2.0 - pz;   // point at the middle of it
        double want = Math.toDegrees(Math.atan2(-cx, cz));                    // Minecraft yaw: 0 = south, 90 = west
        double rel = ((want - mc.player.getYRot()) % 360 + 540) % 360 - 180;   // -180..180, + = to your right
        arrowAt = ((int) Math.round(rel / 45.0) + 8) % 8;
        return (int) Math.round(dist);
    }

    /** Blocks still to place / your blocks a minute, in milliseconds; -1 until you've built for a little while. */
    private static long timeLeft() {
        double pm = Stats.perMinute();
        int left = Materials.totalBlocks() - Materials.placed();
        if (pm < 1 || left <= 0 || Stats.activeMs() < 60_000) return -1;
        return (long) (left / pm * 60_000);
    }

    /** Draws the corner list; returns where it ends. */
    private static int draw(GuiGraphicsExtractor g, Minecraft mc, int x, int y) {
        var s = BuildBlueprintClient.SESSION;
        var font = mc.font;
        boolean layerMode = Materials.showLayer();
        List<Materials.Row> rows = layerMode ? Materials.layerRows() : Materials.rows();
        int shown = 0; for (Materials.Row r : rows) if (!r.done()) shown++;
        int lines = Math.min(Settings.hudLines, shown), rowH = Settings.hudCompact ? 11 : 18;
        boolean complete = Materials.placed() >= Materials.totalBlocks() && Materials.totalBlocks() > 0;

        boolean stats = Settings.hudStats && Stats.started();
        long leftMs = timeLeft();   // guess of how long the rest of the build takes at your speed (-1 = not known yet)
        boolean eta = stats && leftMs > 0 && Settings.timeLeft;
        boolean hint = Settings.nextHint && Hint.pos != null && !complete;
        boolean notPlaced = !s.locked;
        boolean coop = Coop.on();
        int far = Settings.buildArrow ? farAway(mc) : -1;   // arrow back to the build when you're far from it
        String[] mapHelp = MapHelp.lines();   // map art: which map you're on
        int h = 14 + mapHelp.length * 11 + (coop ? 22 : 0) + (far >= 0 ? 11 : 0) + (notPlaced ? 32 : 0) + (Settings.hudBar ? 26 : 0) + (stats ? 11 : 0) + (eta ? 11 : 0) + (hint ? 22 : 0) + 12 + lines * rowH + (shown > lines ? 10 : 0) + (shown == 0 ? 10 : 0) + (Settings.hudHints ? 11 : 0);
        // panel: dark glass with a 1px light edge, like vanilla tooltips
        g.fill(x - 3, y - 3, x + W + 3, y + h, 0xD0100A18);
        g.fill(x - 3, y - 3, x + W + 3, y - 2, 0xFF5A3FA0);
        g.fill(x - 3, y + h - 1, x + W + 3, y + h, 0xFF2A1A60);

        String name = s.blueprint().name == null ? "Blueprint" : s.blueprint().name;
        String tag = s.locked ? "placed" : "";
        int nroom = W - 4 - (tag.isEmpty() ? 0 : font.width(Tr.t(tag)) + 6);
        if (font.width(Tr.t(name)) > nroom) name = font.plainSubstrByWidth(name, nroom - 6) + "..";
        g.text(font, Tr.t(name), x, y, 0xFFFFFF55, true);
        if (!tag.isEmpty()) g.text(font, Tr.t(tag), x + W - font.width(Tr.t(tag)), y, 0xFF55FF55, true);
        int ly = y + 12;
        if (coop) {
            g.text(font, Tr.t("Co-op: " + Coop.where(s.blueprint())), x, ly, UiKit.CYAN, false); ly += 11;
            int wt = Materials.wholeTotal(), pct = wt == 0 ? 0 : (int) (100L * Materials.wholePlaced() / wt);   // every builder's part, from the blocks in the world
            g.text(font, Tr.t("Everyone together: " + pct + "% done"), x, ly, pct >= 100 ? UiKit.GREEN : 0xFF9FD0FF, false); ly += 11;
        }
        for (int i = 0; i < mapHelp.length; i++) { g.text(font, Tr.t(UiKit.fit(font, mapHelp[i], W)), x, ly, i == 0 ? 0xFF7FE0FF : UiKit.MUTED, false); ly += 11; }
        if (far >= 0) {
            String arrow = ARROWS[arrowAt], d = "Your build: " + far + " blocks away";
            g.text(font, arrow, x, ly, 0xFFFFB050, true);
            g.text(font, Tr.t(d), x + font.width(arrow) + 4, ly, 0xFFFFB050, true);
            ly += 11;
        }
        if (notPlaced) {   // still positioning: remind how to move and place it
            g.fill(x - 1, ly - 1, x + W + 1, ly + 30, 0x30FF9020);
            g.fill(x - 1, ly - 1, x + 1, ly + 30, 0xFFFFB050);
            g.text(font, Tr.t("Not placed yet"), x + 4, ly, 0xFFFFB050, true);
            g.text(font, Tr.t("Arrows move it, PgDn turns it"), x + 4, ly + 10, 0xFFCCCCCC, false);
            g.text(font, Tr.t("Shift = 5 blocks · Delete = place"), x + 4, ly + 20, 0xFFCCCCCC, false);
            ly += 32;
        }
        if (Settings.hudBar) {
            bar(g, mc, x, ly, W, Materials.placed(), Materials.totalBlocks(), UiKit.BAR_BUILD, Materials.placed() + "/" + Materials.totalBlocks());
            ly += 13;
            int L = Materials.layer(), top = s.blueprint().sy;
            bar(g, mc, x, ly, W, Materials.layerPlaced(), Materials.layerTotal(), UiKit.BAR_LAYER, "Layer " + (L + 1) + "/" + top);
            ly += 13;
        }
        if (stats) {
            String a = "Time " + Stats.time(Stats.activeMs()), b = Math.round(Stats.perMinute()) + " blocks/min";
            g.text(font, Tr.t(a), x, ly, 0xFFBBBBBB, true);
            g.text(font, Tr.t(b), x + W - font.width(Tr.t(b)), ly, 0xFFBBBBBB, true);
            ly += 11;
            if (eta) { g.text(font, Tr.t("About " + Stats.time(leftMs) + " left at your speed"), x, ly, 0xFF9FD0FF, true); ly += 11; }
        }
        if (hint) {
            // "Next" card: icon, block name and where it is from you
            g.fill(x - 1, ly - 1, x + W + 1, ly + 19, Hint.inHand ? 0x3040FF40 : 0x30FFE040);
            g.fill(x - 1, ly - 1, x + 1, ly + 19, Hint.inHand ? 0xFF60FF60 : 0xFFFFE040);
            if (!Hint.icon.isEmpty()) g.item(Hint.icon, x + 3, ly + 1);
            String n = "Next: " + Hint.name;
            if (font.width(Tr.t(n)) > W - 26) n = font.plainSubstrByWidth(n, W - 32) + "..";
            g.text(font, Tr.t(n), x + 22, ly, 0xFFFFFFFF, true);
            String w = Hint.where(mc.player) + (Hint.inHand ? "  (in hand)" : "");
            if (font.width(Tr.t(w)) > W - 26) w = font.plainSubstrByWidth(w, W - 32) + "..";
            g.text(font, Tr.t(w), x + 22, ly + 10, 0xFFCCCCCC, false);
            ly += 22;
        }
        if (complete) {
            g.text(font, Tr.t("Build complete!"), x, ly + 1, 0xFF55FF55, true); ly += 12;
            g.text(font, Tr.t("PgUp > Remove to clear it"), x, ly, 0xFF999999, false); ly += 10;
        }
        else {
            String head = layerMode ? s.viewName(Materials.layer()) + " needs:" : "Whole build needs:";
            g.text(font, Tr.t(head), x, ly + 1, 0xFFAAAAFF, true);
            String hv = "have/need";
            g.text(font, Tr.t(hv), x + W - font.width(Tr.t(hv)), ly + 1, 0xFF888888, false);
            ly += 12;
            int drawn = 0;
            for (Materials.Row r : rows) {
                if (r.done()) continue;
                if (drawn++ >= lines) break;
                if (drawn % 2 == 0) g.fill(x - 1, ly - 1, x + W + 1, ly + rowH - 1, 0x18FFFFFF);
                boolean cp = Settings.hudCompact;
                if (!cp && !r.icon().isEmpty()) g.item(r.icon(), x, ly);
                String n = r.name();
                String count = (Settings.hudMarks && r.enough() ? "\u2714 " : "") + r.have() + "/" + r.left();
                int room = W - (cp ? 2 : 22) - font.width(Tr.t(count)) - 6;
                if (font.width(Tr.t(n)) > room) n = font.plainSubstrByWidth(n, room - 6) + "..";
                g.text(font, Tr.t(n), x + (cp ? 0 : 20), ly + (cp ? 1 : 5), 0xFFE0E0E0, true);
                g.text(font, Tr.t(count), x + W - font.width(Tr.t(count)), ly + (cp ? 1 : 5), r.enough() ? UiKit.GREEN : UiKit.RED, true);
                ly += rowH;
            }
            if (shown > lines) { g.text(font, Tr.t("+" + (shown - lines) + " more  (Page Up)"), x, ly, 0xFF999999, true); ly += 10; }
            if (shown == 0) { g.text(font, Tr.t("Layer done!"), x, ly, 0xFF55FF55, true); ly += 10; }
        }
        if (Settings.hudHints) g.text(font, Tr.t("Home/End layer · PgUp menu"), x, ly + 1, 0xFF777777, false);
        return y + h;
    }

    /**
     * Layer map (Settings > Extras): the layer you're on, seen from above. Block colours = still to place,
     * dark green = done, red = wrong block, white dot = you. Big builds show the part around you.
     */
    private static void layerMap(GuiGraphicsExtractor g, Minecraft mc, int x, int y) {
        int[] cells = Materials.layerCells();
        int W0 = Materials.mapW(), D0 = Materials.mapD();
        var s = BuildBlueprintClient.SESSION;
        if (cells.length == 0 || W0 == 0 || D0 == 0 || mc.player == null || !s.loaded()) return;
        var bp = s.blueprint();
        int max = 56;
        int pxl = (int) Math.floor(mc.player.getX()) - s.ox, pzl = (int) Math.floor(mc.player.getZ()) - s.oz;
        int w = Math.min(W0, max), d = Math.min(D0, max);
        int x0 = Math.max(0, Math.min(W0 - w, pxl - w / 2)), z0 = Math.max(0, Math.min(D0 - d, pzl - d / 2));
        int cell = Math.max(1, Math.min(6, (W - 4) / Math.max(w, d)));
        int mw = w * cell, mh = d * cell, mx = x + (W - mw) / 2, my = y + 12;
        g.fill(x - 3, y - 3, x + W + 3, my + mh + 4, 0xD0100A18);
        g.fill(x - 3, y - 3, x + W + 3, y - 2, 0xFF5A3FA0);
        g.text(mc.font, "Layer " + (Materials.mapLayer() + 1) + " from above", x, y, 0xFFAAAAFF, true);
        g.fill(mx - 1, my - 1, mx + mw + 1, my + mh + 1, 0xFF000000);
        for (int zz = 0; zz < d; zz++)
            for (int xx = 0; xx < w; xx++) {
                int v = cells[(z0 + zz) * W0 + x0 + xx];
                if (v < 0) continue;
                int st = v >>> 24, pal = v & 0xFFFFFF, col;
                if (st == 2) col = 0xFF2F6B35;
                else if (st == 3) col = 0xFFFF3030;
                else col = 0xFF000000 | (pal < bp.palette.length ? Swapper.colorOf(dev.buildblueprint.core.MaterialMap.blockId(bp.palette[pal])) : 0x808080);
                g.fill(mx + xx * cell, my + zz * cell, mx + xx * cell + cell, my + zz * cell + cell, col);
            }
        int ux = pxl - x0, uz = pzl - z0;
        if (ux >= 0 && uz >= 0 && ux < w && uz < d) {   // you: a white dot with a tick showing where you look
            int cx = mx + ux * cell + cell / 2, cz = my + uz * cell + cell / 2;
            g.fill(cx - 2, cz - 2, cx + 2, cz + 2, 0xFFFFFFFF);
            double yaw = Math.toRadians(PlayerInfo.yaw());
            int fx = (int) Math.round(-Math.sin(yaw) * 5), fz = (int) Math.round(Math.cos(yaw) * 5);
            g.fill(cx + fx - 1, cz + fz - 1, cx + fx + 1, cz + fz + 1, 0xFFFFFF55);
        }
    }

    /** "Build complete!" card in the top middle for a few seconds when the last block is placed. */
    private static void doneCard(GuiGraphicsExtractor g, Minecraft mc) {
        var font = mc.font;
        String a = "Build complete!";
        String b = Stats.completePerMin > 0 ? Stats.completeBlocks + " blocks  ·  " + Stats.time(Stats.completeMs) + "  ·  " + Stats.completePerMin + " a minute"
                : Stats.completeBlocks + " blocks  ·  " + Stats.time(Stats.completeMs);
        String c = "Page Up > Replay to watch it go up", d = "Page Up > Remove to clear it";
        int w = Math.max(font.width(Tr.t(b)), font.width(Tr.t(c))) + 24, x = g.guiWidth() / 2 - w / 2, y = 26;
        UiKit.panel(g, x, y, w, 56, UiKit.GREEN);
        UiKit.center(g, font, a, x + w / 2, y + 6, UiKit.GREEN);
        UiKit.center(g, font, b, x + w / 2, y + 18, UiKit.WHITE);
        UiKit.center(g, font, c, x + w / 2, y + 30, UiKit.CYAN);
        UiKit.center(g, font, d, x + w / 2, y + 42, UiKit.MUTED);
    }
}
