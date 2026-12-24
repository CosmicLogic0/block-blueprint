package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** "Blocks" in Saved builds and Get free builds: what a build needs, and what you already have, before you load it. */
public class NeedScreen extends BbScreen {
    private final Screen parent;
    private final String name;
    private final List<Need.Row> rows;
    private final int percent;
    private int scroll;

    public NeedScreen(Screen parent, String name, Blueprint bp) {
        super(Component.literal(Tr.t("Blocks needed")));
        this.parent = parent; this.name = name;
        Map<String, Integer> need = Need.of(bp), have = Need.yours();
        rows = Need.rows(need, have);
        percent = Need.percent(need, have);
    }

    @Override public boolean isPauseScreen() { return false; }
    private int pw() { return Math.min(360, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int top() { return 50; }
    private int rowH() { return 18; }
    private int rowsFit() { return Math.max(1, (height - 34 - top()) / rowH()); }

    @Override protected void init() {
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", 92)), b -> onClose()).bounds(width / 2 - 50, height - 26, 100, 20).build());
    }
    @Override public void onClose() { Mc.setScreen(parent); }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == 256) { onClose(); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, rows.size() - rowsFit()), scroll - (int) Math.signum(dy) * 2));
        return true;
    }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the blocks a build needs", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), fit = rowsFit(), y = top();
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.BLUE);
        g.text(font, Tr.t(UiKit.fit(font, name, w)), x, 10, UiKit.GOLD, true);
        String p = PlayerInfo.inWorld() ? "You have " + percent + "% of the blocks (carried or in chests nearby)" : "The blocks this build takes";
        g.text(font, Tr.t(UiKit.fit(font, p, w)), x, 23, percent >= 100 ? UiKit.GREEN : UiKit.TEXT, false);
        g.text(font, Tr.t("have"), x + w - 100 - font.width(Tr.t("have")) / 2, 38, UiKit.MUTED, false);
        g.text(font, Tr.t("need"), x + w - 34 - font.width(Tr.t("need")) / 2, 38, UiKit.MUTED, false);
        for (int i = scroll; i < Math.min(rows.size(), scroll + fit); i++, y += rowH()) {
            Need.Row r = rows.get(i);
            boolean ok = r.have >= r.need;
            g.fill(x, y, x + w, y + rowH() - 1, i % 2 == 0 ? 0x14FFFFFF : 0x00000000);
            g.fill(x, y, x + 2, y + rowH() - 1, ok ? UiKit.GREEN : UiKit.RED);
            var icon = Materials.stackFor(r.id);
            if (!icon.isEmpty()) g.item(icon, x + 4, y + 1);
            String n = icon.isEmpty() ? PlayerInfo.pretty(r.id) : icon.getHoverName().getString();
            g.text(font, Tr.t(UiKit.fit(font, n, w - 160)), x + 24, y + 5, icon.isEmpty() ? UiKit.ORANGE : UiKit.WHITE, true);
            String h = String.valueOf(r.have), d = ShoppingScreen.stacks(r.need, icon.isEmpty() ? 64 : Math.max(1, icon.getMaxStackSize()));
            g.text(font, h, x + w - 100 - font.width(h) / 2, y + 5, ok ? UiKit.GREEN : UiKit.RED, true);
            d = r.need < 1000 ? String.valueOf(r.need) : Tr.t(d);
            g.text(font, UiKit.fit(font, d, 66), x + w - 34 - Math.min(66, font.width(d)) / 2, y + 5, UiKit.WHITE, true);
        }
        if (rows.size() > fit) {
            int track = fit * rowH(), sh = Math.max(12, track * fit / rows.size()), sy = top() + (track - sh) * scroll / Math.max(1, rows.size() - fit);
            g.fill(x + w + 1, sy, x + w + 3, sy + sh, 0xFFAAAAAA);
        }
        drawWidgets(g, mouseX, mouseY, delta);
    }
}
