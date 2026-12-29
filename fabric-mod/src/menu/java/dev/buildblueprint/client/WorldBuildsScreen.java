package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * "Builds here" (build menu): every build you have in this world. Click one to go on with it; each keeps its own spot,
 * layer and progress. Another copy puts the same build down again, for a row of houses.
 */
public class WorldBuildsScreen extends BbScreen {
    private final Screen parent;
    private List<SessionStore.Slot> list = new ArrayList<>();
    private int scroll;
    private SessionStore.Slot hovered, sure;   // sure = Remove was clicked once
    private boolean onRemove;

    public WorldBuildsScreen(Screen parent) { super(Component.literal(Tr.t("Builds in this world"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }

    private int pw() { return Math.min(400, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int top() { return 62; }
    private int rowH() { return 24; }
    private int rowsFit() { return Math.max(1, (height - 34 - top()) / rowH()); }

    @Override protected void init() {
        list = SessionStore.others();
        int x = px(), w = pw(), by = height - 26, bw = (w - 8) / 3;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Another copy", bw - 8)), b -> copy()).bounds(x, by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Put the build you're on down again somewhere else, for a row of the same house. The first one stays.")))).build()).active = BuildBlueprintClient.SESSION.loaded();
        int dw = Math.min(100, w / 3);
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "My building", dw - 8)), b -> Mc.setScreen(new DiaryScreen(this))).bounds(x + w - dw, 5, dw, 16)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Blocks per day, building time, milestones and every build you finished.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Add a build", bw - 8)), b -> MenuModule.openSaved()).bounds(x + bw + 4, by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Pick another build from Saved builds. The placed one stays in this world.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", bw - 8)), b -> onClose()).bounds(x + 2 * bw + 8, by, w - 2 * bw - 8, 20).build());
    }

    private void copy() {
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || !PlayerInfo.inWorld()) return;
        Blueprint bp = s.blueprint();
        if (!s.locked) { Chat.bar("Place this one first, then make another copy"); return; }
        if (!SessionStore.makeRoom()) return;
        Coop.off();
        s.load(bp, PlayerInfo.x(), PlayerInfo.y(), PlayerInfo.z(), PlayerInfo.yaw());
        SessionStore.dirty();
        Materials.refresh();
        Mc.setScreen(null);
        Chat.bar("Another copy is in front of you - move it, then place it");
    }

    @Override public void onClose() { Mc.setScreen(BuildBlueprintClient.SESSION.loaded() ? parent : null); }

    @Override public boolean keyPressed(KeyEvent e) {
        if (Modules.menuKey != null && Modules.menuKey.matches(e)) { onClose(); return true; }
        return super.keyPressed(e);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, list.size() - rowsFit()), scroll - (int) Math.signum(dy)));
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        if (hovered == null) return false;
        SessionStore.Slot h = hovered;
        if (onRemove) {   // twice to be sure: the progress of that build goes with it
            if (sure != h) { sure = h; return true; }
            SessionStore.forget(h);
            sure = null; hovered = null;
            list = SessionStore.others();
            scroll = Math.max(0, Math.min(scroll, list.size() - rowsFit()));
            return true;
        }
        if (SessionStore.switchTo(h)) Mc.setScreen(null);
        else list = SessionStore.others();
        return true;
    }

    private static int away(int x, int z) { double dx = x - PlayerInfo.x(), dz = z - PlayerInfo.z(); return (int) Math.round(Math.sqrt(dx * dx + dz * dz)); }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the builds in this world", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), rows = rowsFit(), y = top();
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.GOLD);
        g.text(font, Tr.t("Builds in this world"), x, 10, UiKit.GOLD, true);
        var s = BuildBlueprintClient.SESSION;
        if (s.loaded()) {
            int pct = Materials.wholeTotal() == 0 ? 0 : (int) (100L * Materials.wholePlaced() / Materials.wholeTotal());
            g.fill(x, 24, x + w, 46, (UiKit.GREEN & 0xFFFFFF) | 0x40000000);
            g.fill(x, 24, x + 2, 46, UiKit.GREEN);
            g.text(font, Tr.t(UiKit.fit(font, s.blueprint().name, w - 110)), x + 8, 31, UiKit.WHITE, true);
            String r = "building now  " + pct + "%";
            g.text(font, Tr.t(r), x + w - 6 - font.width(Tr.t(r)), 31, UiKit.GREEN, true);
        } else g.text(font, Tr.t("Click a build to go on with it."), x, 31, UiKit.MUTED, false);
        g.text(font, Tr.t("Your other builds"), x, 51, UiKit.MUTED, false);
        hovered = null; onRemove = false;
        for (int i = scroll; i < Math.min(list.size(), scroll + rows); i++, y += rowH()) {
            SessionStore.Slot b = list.get(i);
            boolean hov = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + rowH();
            String rm = sure == b ? "Sure?" : "Remove";
            int rx = x + w - 8 - font.width(Tr.t(rm));
            boolean onRm = hov && mouseX >= rx - 4;
            if (hov) { hovered = b; onRemove = onRm; }
            g.fill(x, y, x + w, y + rowH() - 1, hov && !onRm ? 0x40FFFFFF : (i % 2 == 0 ? 0x1CFFFFFF : 0x0CFFFFFF));
            g.fill(x, y + rowH() - 2, x + w * b.percent / 100, y + rowH() - 1, UiKit.BAR_BUILD);
            g.text(font, Tr.t(UiKit.fit(font, b.name, w - 80)), x + 6, y + 3, UiKit.WHITE, true);
            String info = b.percent + "% done  ·  " + away(b.x, b.z) + " blocks away  (" + b.x + ", " + b.y + ", " + b.z + ")";
            g.text(font, Tr.t(UiKit.fit(font, info, w - 80)), x + 6, y + 13, UiKit.MUTED, false);
            g.text(font, Tr.t(rm), rx, y + 8, sure == b ? UiKit.RED : onRm ? UiKit.WHITE : UiKit.DIM, false);
        }
        if (list.isEmpty()) UiKit.center(g, font, "No other builds here. Load another one and the placed one stays.", x + w / 2, top() + 12, UiKit.MUTED);
        if (list.size() > rows) {
            int track = rows * rowH(), sh = Math.max(12, track * rows / list.size()), sy = top() + (track - sh) * scroll / Math.max(1, list.size() - rows);
            g.fill(x + w + 1, sy, x + w + 3, sy + sh, 0xFFAAAAAA);
        }
        drawWidgets(g, mouseX, mouseY, delta);
        if (onRemove) g.setComponentTooltipForNextFrame(font, java.util.Collections.singletonList(Component.literal(Tr.t("Take it out of this world. It stays in Saved builds, but its spot and progress here are gone."))), mouseX, mouseY);
    }
}
