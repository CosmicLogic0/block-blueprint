package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Families;
import dev.buildblueprint.core.MaterialMap;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * "Change style" (build menu): change a whole wood, stone or color of the build at once. Left: the ones the build uses
 * (click to pick one or more). Middle: what they become. Right: a picture of how it will look.
 */
public class StyleScreen extends BbScreen {
    private final Screen parent;
    private static int kind = 0;              // Families.WOOD / STONE / COLOR
    private final Set<Families.Family> from = new LinkedHashSet<>();
    private Families.Family to;
    private List<Map.Entry<Families.Family, Integer>> have = new ArrayList<>();
    private List<Families.Family> targets = new ArrayList<>();
    private int scrollFrom, scrollTo, turn;
    private String msg = "";
    private Blueprint shown;                  // the build as it will look
    private String shownKey = "";
    private final BuildPicture pic = new BuildPicture();
    private final Button[] tabs = new Button[3];
    private Button go, undo;

    public StyleScreen(Screen parent) { super(Component.literal(Tr.t("Change style"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }
    private int pw() { return Math.min(470, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int listW() { return Math.min(140, (pw() - 8) / 3); }
    private int listTop() { return 64; }
    private int rows() { return Math.max(3, (height - 48 - listTop()) / 20); }
    private static final String[] KINDS = {"Wood", "Stone", "Color"};
    private static net.minecraft.client.gui.components.Tooltip tip(String t) { return Tooltip.create(Component.literal(Tr.t(t))); }

    @Override protected void init() {
        int x = px(), w = pw(), tw = Math.min(90, (w - 8) / 3);
        for (int i = 0; i < 3; i++) {
            final int k = i;
            tabs[i] = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, KINDS[i], tw - 8)), b -> setKind(k)).bounds(x + i * (tw + 4), 24, tw, 20)
                    .tooltip(tip(i == 0 ? "Planks, logs, stairs, slabs, fences, doors, signs and leaves of a wood." : i == 1 ? "A stone or brick with its stairs, slabs and walls." : "Wool, concrete, terracotta, glass, carpets, beds and the rest of a color.")).build());
        }
        int by = height - 24, bw = (w - 8) / 3;
        go = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Change it", bw - 8)), b -> apply()).bounds(x, by, bw, 20).build());
        undo = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Undo last swap", bw - 8)), b -> {
            if (BuildBlueprintClient.SESSION.undoSwap()) { Materials.refresh(); SessionStore.dirty(); refill(); msg = "Last swap undone."; }
        }).bounds(x + bw + 4, by, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", bw - 8)), b -> onClose()).bounds(x + 2 * (bw + 4), by, w - 2 * (bw + 4), 20).build());
        refill();
        if (have.isEmpty()) for (int k = 0; k < 3; k++) if (!Families.in(Swapper.counts(), k).isEmpty()) { setKind(k); break; }
    }

    private void setKind(int k) { kind = k; from.clear(); to = null; scrollFrom = scrollTo = 0; msg = ""; refill(); }

    /** The lists for the build as it is now. */
    private void refill() {
        have = Families.in(Swapper.counts(), kind);
        from.removeIf(f -> { for (Map.Entry<Families.Family, Integer> e : have) if (e.getKey() == f) return false; return true; });
        if (from.isEmpty() && !have.isEmpty()) from.add(have.get(0).getKey());
        fillTargets();
    }
    private void fillTargets() {
        targets = new ArrayList<>();
        Set<String> blocks = Swapper.counts().keySet();
        for (Families.Family f : Families.ALL) if (f.kind == kind && !(from.size() == 1 && from.contains(f)) && !Families.plan(blocks, from, f, Swapper::exists).isEmpty()) targets.add(f);
        if (to != null && !targets.contains(to)) to = null;
        shownKey = "";
    }

    /** The picture: the build with the change done. */
    private Blueprint preview() {
        Blueprint bp = BuildBlueprintClient.SESSION.blueprint();
        if (bp == null) return null;
        String key = System.identityHashCode(bp) + "|" + (to == null ? "" : to.key) + "|" + from.size() + from.hashCode();
        if (!key.equals(shownKey)) {
            shownKey = key;
            if (to == null) shown = bp;
            else {
                Map<String, String> m = Families.plan(Swapper.counts().keySet(), from, to, Swapper::exists);
                String[] pal = new String[bp.palette.length];
                for (int i = 0; i < pal.length; i++) { String n = m.get(MaterialMap.blockId(bp.palette[i])); pal[i] = n == null ? bp.palette[i] : Swapper.reState(bp.palette[i], n); }
                shown = bp.with(bp.name, pal, bp.cells);
            }
        }
        return shown;
    }

    private void apply() { Safe.run("changing the style", () -> {
        if (to == null || from.isEmpty()) { msg = "Pick what it should become first."; return; }
        Map<String, String> m = Families.plan(Swapper.counts().keySet(), from, to, Swapper::exists);
        int n = Swapper.apply(m);
        msg = "Changed " + n + " blocks to " + nameOf(to) + ".";
        from.clear(); from.add(to); to = null;
        refill();
    }); }

    /** For the automatic test: picks the first other wood (or stone, color) and changes it. Returns what happened. */
    String testChange() {
        if (have.isEmpty() || targets.isEmpty()) return "nothing to change";
        to = targets.get(0);
        String a = from.iterator().next().name; Map<String, Integer> before = Swapper.counts();
        apply();
        return a + ": " + msg + " " + before.size() + " kinds before, " + Swapper.counts().size() + " after";
    }
    void testPick(int i) { if (i < targets.size()) to = targets.get(i); }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        int row = (int) Math.floor((e.y() - listTop() - 2) / 20), x = px();
        if (row < 0 || row >= rows()) return false;
        if (e.x() >= x && e.x() < x + listW()) {
            int i = row + scrollFrom;
            if (i < have.size()) {   // click picks one more, or takes it out again (one always stays picked)
                Families.Family f = have.get(i).getKey();
                if (from.contains(f)) { if (from.size() > 1) from.remove(f); } else { if (from.size() == 1 && have.size() > 1 && !shiftLike()) from.clear(); from.add(f); }
                msg = ""; fillTargets();
            }
            return true;
        }
        int tx = x + listW() + 4;
        if (e.x() >= tx && e.x() < tx + listW()) {
            int i = row + scrollTo;
            if (i < targets.size()) { to = targets.get(i); msg = ""; if (dbl) apply(); }
            return true;
        }
        if (e.x() >= tx + listW() + 4) { turn = (turn + 1) % 4; return true; }
        return false;
    }
    private static boolean shiftLike() { var mc = net.minecraft.client.Minecraft.getInstance(); return mc.hasShiftDown(); }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int d = (int) Math.signum(dy) * 2;
        if (x < px() + listW() + 2) scrollFrom = Math.max(0, Math.min(Math.max(0, have.size() - rows()), scrollFrom - d));
        else scrollTo = Math.max(0, Math.min(Math.max(0, targets.size() - rows()), scrollTo - d));
        return true;
    }
    @Override public void onClose() { Materials.refresh(); Mc.setScreen(parent); }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the style screen", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), lw = listW(), top = listTop(), bot = top + rows() * 20 + 4, tx = x + lw + 4, picX = tx + lw + 4, picW = x + w - picX;
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.ORANGE);
        g.text(font, Tr.t("Change style"), x, 10, UiKit.GOLD, true);
        String sub = "Change a whole wood, stone or color at once";
        if (font.width(Tr.t(sub)) + 90 < w) g.text(font, Tr.t(sub), x + w - font.width(Tr.t(sub)), 10, UiKit.MUTED, false);
        for (int i = 0; i < 3; i++) tabs[i].active = i != kind;
        g.text(font, Tr.t(UiKit.fit(font, "In your build", lw)), x + 2, top - 12, UiKit.MUTED, false);
        g.text(font, Tr.t(UiKit.fit(font, "Becomes", lw)), tx + 2, top - 12, UiKit.MUTED, false);
        g.fill(x, top, x + lw, bot, 0xFF15151C); g.fill(tx, top, tx + lw, bot, 0xFF15151C); g.fill(picX, top - 14, x + w, bot, 0xFF15151C);
        for (int r = 0; r < rows() && r + scrollFrom < have.size(); r++) {
            Map.Entry<Families.Family, Integer> e = have.get(r + scrollFrom);
            row(g, e.getKey(), x + 2, top + 2 + r * 20, lw - 4, from.contains(e.getKey()), mouseX, mouseY, e.getValue());
        }
        for (int r = 0; r < rows() && r + scrollTo < targets.size(); r++) row(g, targets.get(r + scrollTo), tx + 2, top + 2 + r * 20, lw - 4, targets.get(r + scrollTo) == to, mouseX, mouseY, -1);
        if (have.isEmpty()) UiKit.center(g, font, UiKit.fit(font, "None here", lw - 6), x + lw / 2, top + 10, UiKit.MUTED);
        bar(g, x + lw - 2, top, bot, have.size(), scrollFrom); bar(g, tx + lw - 2, top, bot, targets.size(), scrollTo);
        Blueprint p = preview();
        if (p != null && picW > 40) pic.draw(g, p, turn, 0, 1f, 0, 0, picX + 2, top - 12, picW - 4, bot - top + 8);
        // what will happen
        String line = msg; int col = UiKit.GREEN;
        if (line.isEmpty()) {
            col = UiKit.MUTED;
            if (to == null) line = have.size() > 1 ? "Pick what it becomes  ·  Shift-click on the left picks more than one" : "Pick what it becomes";
            else {
                int n = 0; Map<String, Integer> c = Swapper.counts();
                for (String b : Families.plan(c.keySet(), from, to, Swapper::exists).keySet()) n += c.getOrDefault(b, 0);
                List<String> stay = Families.left(c.keySet(), from, to, Swapper::exists);
                line = n + " blocks change" + (stay.isEmpty() ? "" : "  ·  these stay: " + names(stay));
                if (!stay.isEmpty()) col = UiKit.ORANGE;
            }
        }
        UiKit.center(g, font, UiKit.fit(font, line, w - 4), x + w / 2, bot + 5, col);
        go.active = to != null; undo.active = BuildBlueprintClient.SESSION.canUndoSwap();
        drawWidgets(g, mouseX, mouseY, delta);
    }
    /** English: "Stone bricks". Other languages: the game's own name of its main block, already translated. */
    private static String nameOf(Families.Family f) {
        if (Tr.lang().equals("en")) return f.name;
        net.minecraft.world.item.ItemStack icon = Materials.stackFor(f.iconId());
        return icon.isEmpty() ? f.name : icon.getHoverName().getString();
    }
    private static String names(List<String> ids) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ids.size() && i < 3; i++) { if (i > 0) b.append(", "); net.minecraft.world.item.ItemStack st = Materials.stackFor(ids.get(i)); b.append(st.isEmpty() ? PlayerInfo.pretty(ids.get(i)) : st.getHoverName().getString()); }
        return ids.size() > 3 ? b + "..." : b.toString();
    }
    private void row(GuiGraphicsExtractor g, Families.Family f, int x, int y, int w, boolean on, int mouseX, int mouseY, int count) {
        boolean hov = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 19;
        g.fill(x, y, x + w, y + 19, on ? 0xFF4A3A18 : hov ? 0xFF33334A : 0xFF20202A);
        if (on) { g.fill(x, y, x + w, y + 1, UiKit.GOLD); g.fill(x, y + 18, x + w, y + 19, UiKit.GOLD); }
        net.minecraft.world.item.ItemStack icon = Materials.stackFor(f.iconId());
        if (!icon.isEmpty()) g.item(icon, x + 1, y + 1);
        String n = count < 0 ? "" : String.valueOf(count);
        int nw = n.isEmpty() ? 0 : font.width(n) + 6;
        g.text(font, Tr.t(UiKit.fit(font, nameOf(f), w - 24 - nw)), x + 20, y + 6, on ? UiKit.WHITE : UiKit.TEXT, false);
        if (nw > 0) g.text(font, n, x + w - nw + 1, y + 6, UiKit.MUTED, false);
    }
    private void bar(GuiGraphicsExtractor g, int x, int top, int bot, int size, int at) {
        if (size <= rows()) return;
        int track = bot - top - 4, sh = Math.max(12, track * rows() / size), sy = top + 2 + (track - sh) * at / Math.max(1, size - rows());
        g.fill(x, sy, x + 2, sy + sh, 0xFFAAAAAA);
    }
}
