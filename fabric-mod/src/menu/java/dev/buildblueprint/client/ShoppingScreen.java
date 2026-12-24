package dev.buildblueprint.client;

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
 * Shopping list (build menu > Shopping list): what you still have to get for the build, after counting what you carry
 * and what's in the chests you've opened nearby, in stacks. Copy it to paste in a chat or a note, or to print.
 * Gather run: click a line to tick it off once it's packed; the top line says how many inventory slots / shulker
 * boxes the rest takes.
 */
public class ShoppingScreen extends BbScreen {
    private final Screen parent;
    /** What the list is for: 0 = the whole build, 1 = the layer you're on, more = that many layers from the lowest unfinished one. */
    private int span;
    private static final int[] SPANS = {0, 1, 3, 5, 10, 20};
    private int scroll;
    private String msg = "";

    /** One line: the block, how many the build still needs, carried, in chests, still to get. */
    private record Line(Materials.Row row, int need, int have, int chest, int chests, int get, int per) {
        /** Inventory slots what's still to get takes. */
        int slots() { return (get + per - 1) / per; }
    }

    /** Gather run: lines ticked off as packed, for this build (cleared when another build is loaded). */
    private static final java.util.Set<String> packed = new java.util.HashSet<>();
    private static String packedFor = "";
    private Line hovered;

    public ShoppingScreen(Screen parent, boolean layer) { super(Component.literal(Tr.t("Shopping list"))); this.parent = parent; this.span = layer ? 1 : 0; }

    private List<Materials.Row> source() { return span == 0 ? Materials.rows() : span == 1 ? Materials.layerRows() : Trip.rows(span); }
    private String spanName() { return span == 0 ? "Whole build" : span == 1 ? BuildBlueprintClient.SESSION.loaded() ? BuildBlueprintClient.SESSION.viewName(Materials.layer()) : "Layer" : Trip.name(span); }
    private String spanLabel() { return span == 0 ? "For: whole build" : span == 1 ? "For: this layer" : "For: next " + span + " layers"; }

    @Override public boolean isPauseScreen() { return false; }

    private int pw() { return Math.min(470, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int top() { return 46; }
    private int rowH() { return 18; }
    private int rowsFit() { return Math.max(1, (height - 40 - top() - 14) / rowH()); }

    private List<Line> lines() {
        List<Line> get = new ArrayList<>(), ready = new ArrayList<>();
        for (Materials.Row r : source()) {
            if (r.left() <= 0) continue;
            int[] ch = Chests.nearby(r.id(), 48);
            int g = Math.max(0, r.left() - r.have() - ch[0]);
            int per = r.icon().isEmpty() ? 64 : Math.max(1, r.icon().getMaxStackSize());
            (g > 0 ? get : ready).add(new Line(r, r.left(), r.have(), ch[0], ch[1], g, per));
        }
        get.sort((a, b) -> Integer.compare(ticked(a) ? 1 : 0, ticked(b) ? 1 : 0) != 0 ? Integer.compare(ticked(a) ? 1 : 0, ticked(b) ? 1 : 0) : Integer.compare(b.get, a.get));
        get.addAll(ready);
        return get;
    }

    private static boolean ticked(Line l) { syncPacked(); return packed.contains(l.row.id()); }
    private static void syncPacked() {
        var s = BuildBlueprintClient.SESSION;
        String k = s.loaded() ? String.valueOf(s.blueprint().name) + "/" + s.blueprint().sx + "x" + s.blueprint().sy + "x" + s.blueprint().sz : "";
        if (!k.equals(packedFor)) { packed.clear(); packedFor = k; }
    }

    /** "To carry: 40 stacks - 2 shulker boxes" for the lines not ticked off yet. */
    static String carry(int slots) {
        if (slots == 0) return "Everything is packed!";
        int boxes = (slots + 26) / 27;
        if (slots == 1) return "To carry: 1 stack - fits in your inventory";
        if (slots <= 27) return "To carry: " + slots + " stacks - fits in your inventory";
        return boxes == 1 ? "To carry: " + slots + " stacks - 1 shulker box" : "To carry: " + slots + " stacks - " + boxes + " shulker boxes";
    }
    private int slotsLeft(List<Line> ls) { int n = 0; for (Line l : ls) if (l.get > 0 && !ticked(l)) n += l.slots(); return n; }

    @Override protected void init() {
        int x = px(), w = pw(), by = height - 26, bw = (w - 8) / 3;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, spanLabel(), bw - 8)), b -> {
                    int i = 0; while (i < SPANS.length && SPANS[i] != span) i++;
                    span = SPANS[(i + 1) % SPANS.length]; scroll = 0; msg = "";
                    b.setMessage(Component.literal(UiKit.fit(font, spanLabel(), bw - 8)));
                }).bounds(x + bw + 4, by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("What to pack for: the whole build, the layer you're on, or the next few layers for one trip.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Copy list", bw - 8)), b -> copy()).bounds(x, by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Copy the list as text, to paste in a chat or a note, or to print.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", (w - 2 * bw - 8) - 8)), b -> onClose()).bounds(x + 2 * bw + 8, by, w - 2 * bw - 8, 20).build());
    }

    static String stacks(int n) { return stacks(n, 64); }
    static String stacks(int n, int per) {
        if (per < 16) return String.valueOf(n);
        int st = n / per, rest = n % per;
        if (st == 0) return String.valueOf(n);
        if (st == 1) return rest > 0 ? "1 stack + " + rest : "1 stack";
        return rest > 0 ? st + " stacks + " + rest : st + " stacks";
    }

    private void copy() {
        var s = BuildBlueprintClient.SESSION;
        StringBuilder sb = new StringBuilder();
        sb.append(Tr.t("Shopping list")).append(" - ").append(s.loaded() && s.blueprint().name != null ? s.blueprint().name : "Build")
                .append(" (").append(Tr.t(spanName())).append(")\n");
        List<Line> ls = lines();
        boolean any = false;
        for (Line l : ls) if (l.get > 0) {
            if (!any) { sb.append(Tr.t("To get:")).append(" ").append(Tr.t(carry(slotsLeft(ls)))).append('\n'); any = true; }
            sb.append(ticked(l) ? "[x] " : "[ ] ").append(l.row.name()).append(": ").append(l.get).append(l.get >= l.per && l.per >= 16 ? " (" + Tr.t(stacks(l.get, l.per)) + ")" : "").append('\n');
        }
        boolean head = false;
        for (Line l : ls) if (l.get == 0) {
            if (!head) { sb.append(Tr.t("Already got (carried or in chests):")).append('\n'); head = true; }
            sb.append("- ").append(l.row.name()).append(": ").append(l.need).append('\n');
        }
        if (ls.isEmpty()) sb.append(Tr.t("Nothing left to get!")).append('\n');
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(sb.toString());
        msg = "Copied - paste it anywhere (Ctrl+V)";
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.max(0, Math.min(Math.max(0, lines().size() - rowsFit()), scroll - (int) Math.signum(dy) * 2));
        return true;
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        if (hovered != null && hovered.get > 0) {   // tick off / untick a line of the gather run
            syncPacked();
            if (!packed.remove(hovered.row.id())) packed.add(hovered.row.id());
            msg = "";
            return true;
        }
        return false;
    }
    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == 256) { onClose(); return true; }
        return super.keyPressed(e);
    }
    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the shopping list", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), t = top(), rows = rowsFit();
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.BLUE);
        g.text(font, Tr.t("Shopping list"), x, 10, UiKit.GOLD, true);
        g.text(font, Tr.t(UiKit.fit(font, Trip.line().isEmpty() ? "What you still have to get, after what you carry and the chests you've opened nearby." : Trip.line(), w)), x, 22, Trip.line().startsWith("You carry") ? UiKit.GREEN : UiKit.MUTED, false);
        String what = spanName();
        g.text(font, Tr.t(what), x, 34, UiKit.TEXT, false);
        List<Line> ls = lines();
        if (!ls.isEmpty()) { String c = Tr.t(carry(slotsLeft(ls))); g.text(font, c, x + w - font.width(c), 34, UiKit.GOLD, false); }
        int cNeed = x + w - 196, cHave = x + w - 146, cChest = x + w - 96, cGet = x + w - 40;
        g.text(font, Tr.t("need"), cNeed - font.width(Tr.t("need")) / 2, t, UiKit.MUTED, false);
        g.text(font, Tr.t("carried"), cHave - font.width(Tr.t("carried")) / 2, t, UiKit.MUTED, false);
        g.text(font, Tr.t("in chests"), cChest - font.width(Tr.t("in chests")) / 2, t, UiKit.MUTED, false);
        g.text(font, Tr.t("to get"), cGet - font.width(Tr.t("to get")) / 2, t, UiKit.GOLD, false);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, ls.size() - rows)));
        int y = t + 12;
        String tip = null;
        hovered = null;
        for (int i = scroll; i < Math.min(ls.size(), scroll + rows); i++, y += rowH()) {
            Line l = ls.get(i);
            boolean hov = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + rowH();
            boolean tick = l.get > 0 && ticked(l);
            if (hov) hovered = l;
            g.fill(x, y, x + w, y + rowH() - 1, hov ? 0x40FFFFFF : (i % 2 == 0 ? 0x14FFFFFF : 0x00000000));
            g.fill(x, y, x + 2, y + rowH() - 1, l.get > 0 && !tick ? UiKit.RED : UiKit.GREEN);
            if (!l.row.icon().isEmpty()) g.item(l.row.icon(), x + 4, y + 1);
            if (tick) { g.fill(x + 4, y + 1, x + 20, y + 17, 0x9A000000); g.text(font, "x", x + 10, y + 5, UiKit.GREEN, true); }
            g.text(font, Tr.t(UiKit.fit(font, l.row.name(), cNeed - x - 50)), x + 24, y + 5, l.get > 0 && !tick ? UiKit.WHITE : UiKit.DIM, true);
            num(g, String.valueOf(l.need), cNeed, y + 5, UiKit.TEXT);
            num(g, String.valueOf(l.have), cHave, y + 5, l.have > 0 ? UiKit.GREEN : UiKit.DIM);
            num(g, String.valueOf(l.chest), cChest, y + 5, l.chest > 0 ? 0xFF9FF0FF : UiKit.DIM);
            num(g, tick ? Tr.t("all packed") : l.get > 0 ? stacks(l.get, l.per) : "got it", cGet, y + 5, l.get > 0 && !tick ? UiKit.GOLD : UiKit.GREEN);
            if (hov && tick) tip = "Packed. Click to untick.";
            else if (hov && l.get > 0 && l.chests == 0) tip = "Click to tick it off when it's packed.";
            else if (hov && l.chests > 0) tip = l.chests == 1 ? l.chest + " in 1 chest near you" : l.chest + " in " + l.chests + " chests near you";
        }
        if (ls.isEmpty()) UiKit.center(g, font, BuildBlueprintClient.SESSION.loaded() ? "Nothing left to get!" : "Load a build first (Saved builds).", x + w / 2, t + 24, UiKit.MUTED);
        if (ls.size() > rows) {
            int track = rows * rowH(), sh = Math.max(12, track * rows / ls.size()), sy = t + 12 + (track - sh) * scroll / Math.max(1, ls.size() - rows);
            g.fill(x + w + 1, sy, x + w + 3, sy + sh, 0xFFAAAAAA);
        }
        UiKit.center(g, font, msg.isEmpty() ? (Chests.remembered() == 0 ? "Open your chests once so their blocks are counted." : "Chests within 48 blocks are counted.") : msg,
                x + w / 2, height - 38, msg.isEmpty() ? UiKit.DIM : UiKit.GREEN);
        drawWidgets(g, mouseX, mouseY, delta);
        if (tip != null) g.setComponentTooltipForNextFrame(font, java.util.Collections.singletonList(Component.literal(Tr.t(tip))), mouseX, mouseY);
    }

    private void num(GuiGraphicsExtractor g, String s, int cx, int y, int color) { g.text(font, Tr.t(s), cx - font.width(Tr.t(s)) / 2, y, color, true); }
}
