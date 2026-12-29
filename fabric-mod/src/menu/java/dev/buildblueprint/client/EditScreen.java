package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Slices;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * "Edit" (build menu, before a build is placed): pick a part of the build - some floors, or a stretch of its width or
 * depth - then keep only that part, take it out, or repeat it (one more floor, a longer hall, a taller tower).
 */
public class EditScreen extends BbScreen {
    private final Screen parent;
    private static final String[] AXES = {"Width", "Floors", "Depth"};
    private static final String[] AXIS_TIPS = {"Pick a stretch of the build's width.", "Pick layers, from the bottom up.", "Pick a stretch of the build's depth."};
    private int axis = Slices.Y, from, to, times = 1, turn;
    private String msg = "";
    private Blueprint shown; private String shownKey = "";
    private final BuildPicture pic = new BuildPicture();
    private static final int MAX = 8_000_000;

    public EditScreen(Screen parent) { super(Component.literal(Tr.t("Edit build"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }
    private int pw() { return Math.min(440, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int leftW() { return Math.min(190, pw() / 2); }
    private static net.minecraft.client.gui.components.Tooltip tip(String t) { return Tooltip.create(Component.literal(Tr.t(t))); }
    private static Blueprint bp() { return BuildBlueprintClient.SESSION.blueprint(); }
    private int n() { return bp() == null ? 1 : Slices.length(bp(), axis); }

    private Button btn(String text, int x, int y, int w, String tip, Runnable r) {
        return addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, text, w - 6)), b -> Safe.run("editing the build", r)).bounds(x, y, w, 18).tooltip(tip(tip)).build());
    }

    @Override protected void init() {
        int x = px(), lw = leftW(), y = 26, w3 = (lw - 8) / 3;
        if (bp() == null) { btn("Back", width / 2 - 50, height - 24, 100, "Back to the build menu.", this::onClose); return; }
        for (int i = 0; i < 3; i++) { final int a = i; btn(AXES[i], x + i * (w3 + 4), y, w3, AXIS_TIPS[i], () -> { axis = a; from = to = 0; msg = ""; again(); }).active = axis != i; }
        y += 34;
        stepper(x, y, "first", d -> { from = Math.max(0, Math.min(to, from + d)); });
        y += 22;
        stepper(x, y, "last", d -> { to = Math.max(from, Math.min(n() - 1, to + d)); });
        y += 28;
        boolean all = from == 0 && to == n() - 1;
        btn("Keep only this part", x, y, lw, "Everything else goes.", () -> change(Slices.keep(from, to), from, "Kept only that part")).active = !all;
        y += 21;
        btn("Take this part out", x, y, lw, "The rest moves together to close the gap.", () -> change(Slices.cut(n(), from, to), 0, "Took that part out")).active = !all;
        y += 21;
        btn(times == 1 ? "Repeat it once" : "Repeat it " + times + " times", x, y, lw - 44, "Puts the same part in again right after itself: one more floor, or a longer hall.", () -> change(Slices.repeat(n(), from, to, times), 0, "Repeated that part"));
        btn("-", x + lw - 40, y, 18, "One time less", () -> { times = Math.max(1, times - 1); again(); });
        btn("+", x + lw - 20, y, 18, "One time more", () -> { times = Math.min(50, times + 1); again(); });
        int by = height - 24, bw = (pw() - 8) / 3;
        btn("Undo", x, by, bw, "Takes the last change back (Ctrl+Z).", () -> { if (BuildBlueprintClient.SESSION.undoPlace()) { SessionStore.dirty(); Materials.refresh(); fix(); msg = "Undone."; again(); } });
        btn("Save as new build", x + bw + 4, by, bw, "Puts the build as it is now in Saved builds, under a new name.", this::saveCopy);
        btn("Back", x + 2 * (bw + 4), by, pw() - 2 * (bw + 4), "Back to the build menu.", this::onClose);
    }
    private interface Step { void by(int d); }
    /** [-5] [-] ... [+] [+5] in front of a line of text (drawn in draw). */
    private void stepper(int x, int y, String what, Step s) {
        int lw = leftW();
        int[][] b = {{-5, x, 24}, {-1, x + 26, 18}, {1, x + lw - 44, 18}, {5, x + lw - 24, 24}};
        for (int[] q : b) { final int d = q[0]; btn((d > 0 ? "+" : "") + d, q[1], y, q[2], what.equals("first") ? "Move where the part starts." : "Move where the part ends.", () -> { s.by(d); msg = ""; again(); }); }
    }
    private void again() { Mc.setScreen(this); }   // sets the buttons up again
    private void fix() { to = Math.max(0, Math.min(to, n() - 1)); from = Math.max(0, Math.min(from, to)); }

    /** Makes the change; the blocks that stay keep their place in the world (shift = how many slices were cut off in front). */
    private void change(int[] order, int shift, String said) {
        Blueprint b = bp();
        var s = BuildBlueprintClient.SESSION;
        if (b == null || s.locked) return;
        if (order.length == 0) { msg = "Nothing would be left."; return; }
        long size = (long) b.cells.length / n() * order.length;
        if (size > MAX) { msg = "That would get too big."; return; }
        s.edit(Slices.take(b, axis, order), axis == Slices.X ? shift : 0, axis == Slices.Y ? shift : 0, axis == Slices.Z ? shift : 0);
        SessionStore.dirty(); Materials.refresh();
        Blueprint now = bp();
        fix();
        msg = said + ": now " + now.sx + " x " + now.sy + " x " + now.sz + ".";
        again();
    }

    private void saveCopy() {
        Blueprint b = bp();
        if (b == null) return;
        try {
            String name = (b.name == null ? "Build" : b.name) + " (edited)";
            SavedBuilds.save(name, b);
            msg = "Saved as \"" + name + "\".";
        } catch (Exception ex) { msg = "Couldn't save: " + ex.getMessage(); }
    }

    /** For the automatic test: one more floor on top, then only the lower half, and both back. */
    String testEdit() {
        Blueprint b = bp(); String at = where();
        axis = Slices.Y; from = to = b.sy - 1; change(Slices.repeat(n(), from, to, 2), 0, "Repeated that part"); int tall = bp().sy;
        from = 1; to = Math.max(1, b.sy / 2); change(Slices.keep(from, to), from, "Kept only that part"); String cut = bp().sx + "x" + bp().sy + "x" + bp().sz + " " + where();
        var s = BuildBlueprintClient.SESSION; boolean back = s.undoPlace() && s.undoPlace() && bp() == b && where().equals(at);
        fix(); from = to = 0; axis = Slices.Y; msg = ""; again();
        return b.sy + " layers, repeated " + tall + ", cut " + cut + " (from " + at + "), undo " + back;
    }
    private static String where() { var s = BuildBlueprintClient.SESSION; return s.ox + "," + s.oy + "," + s.oz; }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        if (e.x() > px() + leftW() + 6 && e.y() > 26 && e.y() < height - 30) { turn = (turn + 1) % 4; return true; }
        return false;
    }
    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the edit screen", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), lw = leftW();
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.GREEN);
        g.text(font, Tr.t("Edit build"), x, 10, UiKit.GOLD, true);
        Blueprint b = bp();
        if (b == null) { UiKit.center(g, font, "Load a build first (Saved builds).", width / 2, 60, UiKit.MUTED); drawWidgets(g, mouseX, mouseY, delta); return; }
        String size = b.sx + " x " + b.sy + " x " + b.sz + "  ·  " + b.name;
        int tx = Math.max(74, font.width(Tr.t("Edit build")) + 10);
        g.text(font, Tr.t(UiKit.fit(font, size, w - tx - 6)), x + tx, 10, UiKit.MUTED, false);
        g.text(font, Tr.t("The part (1 to " + n() + "):"), x, 49, UiKit.MUTED, false);
        boolean fl = axis == Slices.Y;
        UiKit.center(g, font, fl ? "From: layer " + (from + 1) : "From: slice " + (from + 1), x + lw / 2, 65, UiKit.WHITE);
        UiKit.center(g, font, fl ? "To: layer " + (to + 1) : "To: slice " + (to + 1), x + lw / 2, 87, UiKit.WHITE);
        int bx = x + lw + 8, bw = x + w - bx, bot = height - 44;
        g.fill(bx, 26, bx + bw, bot, 0xFF15151C);
        String key = System.identityHashCode(b) + "|" + axis + "|" + from + "|" + to;
        if (!key.equals(shownKey)) { shownKey = key; shown = b.cells.length > MAX ? b : Slices.highlight(b, axis, from, to, "minecraft:gray_concrete"); }
        pic.draw(g, shown, turn, 0, 1f, 0, 0, bx + 2, 28, bw - 4, bot - 30);
        UiKit.center(g, font, UiKit.fit(font, msg.isEmpty() ? "The picked part is in color  ·  click the picture to turn it" : msg, w), x + w / 2, height - 38, msg.isEmpty() ? UiKit.MUTED : UiKit.GREEN);
        drawWidgets(g, mouseX, mouseY, delta);
    }
}
