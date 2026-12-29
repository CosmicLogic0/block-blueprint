package dev.buildblueprint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** "Space check" (build menu): what has to be dug away for the build to fit here, and where its bottom hangs in the air. */
public class SpaceScreen extends BBScreen {
    private final Screen parent;
    private SpaceCheck.Result r;
    private int scroll;
    private String msg = "";

    public SpaceScreen(Screen parent) { super(Component.literal(Tr.t("Space check"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }
    private int pw() { return Math.min(340, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int top() { return 58; }
    private int rows() { return Math.max(2, (height - 62 - top()) / 18); }
    private static net.minecraft.client.gui.components.Tooltip tip(String t) { return Tooltip.create(Component.literal(Tr.t(t))); }

    @Override protected void init() {
        if (r == null) r = SpaceCheck.check();
        int x = px(), w = pw(), by = height - 24, bw = (w - 4) / 2;
        var s = BuildBlueprintClient.SESSION;
        Button show = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, SpaceCheck.showing ? "Hide the boxes" : "Show in the world", bw - 8)), b -> { SpaceCheck.toggle(); if (SpaceCheck.showing) Mc.setScreen(null); else Mc.setScreen(new SpaceScreen(parent)); })
                .bounds(x, by - 24, bw, 20).tooltip(tip("Purple boxes around the blocks that have to go (the nearest 400). They disappear as you dig.")).build());
        show.active = SpaceCheck.showing || (r != null && r.digTotal > 0);
        Button best = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Best height", bw - 8)), b -> best()).bounds(x + bw + 4, by - 24, bw, 20)
                .tooltip(tip(s.locked ? "Unlock the build first, then it can move." : "Moves the build up or down to where you have the least to dig and to fill.")).build());
        best.active = r != null && !s.locked;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Check again", bw - 8)), b -> { r = SpaceCheck.check(); scroll = 0; msg = ""; }).bounds(x, by, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", bw - 8)), b -> onClose()).bounds(x + bw + 4, by, bw, 20).build());
    }

    private void best() { Safe.run("finding the best height", () -> {
        int d = SpaceCheck.bestHeight();
        var s = BuildBlueprintClient.SESSION;
        if (d == 0) { msg = "This is the best height already."; return; }
        s.mark(); s.put(s.ox, s.oy + d, s.oz);
        SessionStore.dirty(); Materials.refresh();
        r = SpaceCheck.check(); scroll = 0;
        int down = -d;
        msg = d > 0 ? "Moved up " + d + "  ·  Ctrl+Z puts it back" : "Moved down " + down + "  ·  Ctrl+Z puts it back";
    }); }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int n = r == null ? 0 : r.dig.size();
        scroll = Math.max(0, Math.min(Math.max(0, n - rows()), scroll - (int) Math.signum(dy) * 2));
        return true;
    }
    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float delta) { Safe.run("the space check", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), y = top();
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.CYAN);
        g.drawString(font, Tr.t("Space check"), x, 10, UiKit.GOLD, true);
        if (r == null) {
            UiKit.center(g, font, UiKit.fit(font, SpaceCheck.tooBig() ? "This build is too big to check." : "Load a build first (Saved builds).", w), x + w / 2, 60, UiKit.MUTED);
            super.extractRenderState(g, mouseX, mouseY, delta);
            return;
        }
        String a = r.digTotal == 0 ? "Nothing is in the way." : r.digTotal == 1 ? "1 block to dig away" : r.digTotal + " blocks to dig away";
        g.drawString(font, Tr.t(UiKit.fit(font, a, w)), x, 24, r.digTotal == 0 ? UiKit.GREEN : UiKit.ORANGE, false);
        String b = r.gaps == 0 ? "The whole bottom stands on something." : r.gaps + " of " + r.bottom + " bottom blocks hang in the air" + (r.deepest > 1 ? ", up to " + (r.deepest >= 32 ? "32+" : String.valueOf(r.deepest)) + " deep" : "");
        g.drawString(font, Tr.t(UiKit.fit(font, b, w)), x, 36, r.gaps == 0 ? UiKit.GREEN : UiKit.ORANGE, false);
        if (r.unseen > 0) g.drawString(font, Tr.t(UiKit.fit(font, "Part of it is too far away to see.", w)), x, 47, UiKit.MUTED, false);
        List<Map.Entry<String, Integer>> list = new ArrayList<>(r.dig.entrySet());
        for (int i = scroll; i < Math.min(list.size(), scroll + rows()); i++, y += 18) {
            Map.Entry<String, Integer> e = list.get(i);
            g.fill(x, y, x + w, y + 17, i % 2 == 0 ? 0x14FFFFFF : 0x08FFFFFF);
            var icon = Materials.stackFor(e.getKey());
            if (!icon.isEmpty()) g.renderItem(icon, x + 3, y);
            String n = icon.isEmpty() ? PlayerInfo.pretty(e.getKey()) : icon.getHoverName().getString();
            g.drawString(font, Tr.t(UiKit.fit(font, n, w - 90)), x + 23, y + 5, UiKit.WHITE, true);
            String c = String.valueOf(e.getValue());
            g.drawString(font, c, x + w - 8 - font.width(c), y + 5, UiKit.ORANGE, true);
        }
        if (list.size() > rows()) {
            int track = rows() * 18, sh = Math.max(12, track * rows() / list.size()), sy = top() + (track - sh) * scroll / Math.max(1, list.size() - rows());
            g.fill(x + w + 1, sy, x + w + 3, sy + sh, 0xFFAAAAAA);
        }
        if (!msg.isEmpty()) UiKit.center(g, font, UiKit.fit(font, msg, w), x + w / 2, height - 60, UiKit.GREEN);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
}
