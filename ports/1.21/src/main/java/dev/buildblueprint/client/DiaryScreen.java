package dev.buildblueprint.client;

import dev.buildblueprint.core.Diary;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** "My building": blocks per day, streak, milestones, your most used blocks and every build you finished. */
public class DiaryScreen extends BBScreen {
    private final Screen parent;
    private static boolean doneTab = false;
    private int scroll;
    private static final int[] GOALS = {0, 100, 250, 500, 1000, 2500};

    public DiaryScreen(Screen parent) { super(Component.literal(Tr.t("My building"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }
    private int pw() { return Math.min(420, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private static net.minecraft.client.gui.components.Tooltip tip(String t) { return Tooltip.create(Component.literal(Tr.t(t))); }
    private int listTop() { return 52; }
    private int rows() { return Math.max(2, (height - 36 - listTop()) / 18); }

    @Override protected void init() {
        int x = px(), w = pw(), by = height - 26, bw = (w - 8) / 3;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, doneTab ? "Days and blocks" : "Finished builds", bw - 8)), b -> { doneTab = !doneTab; Mc.setScreen(new DiaryScreen(parent)); }).bounds(x, by, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, goal(), bw - 8)), b -> {
            int i = 0; for (int k = 0; k < GOALS.length; k++) if (GOALS[k] == Settings.dayGoal) i = k;
            Settings.dayGoal = GOALS[(i + 1) % GOALS.length]; Settings.save(); b.setMessage(Component.literal(UiKit.fit(font, goal(), bw - 8)));
        }).bounds(x + bw + 4, by, bw, 20).tooltip(tip("How many blocks you want to place in a day. The mod tells you when you get there.")).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", bw - 8)), b -> onClose()).bounds(x + 2 * (bw + 4), by, w - 2 * (bw + 4), 20).build());
    }
    static void testDone(boolean on) { doneTab = on; }
    private static String goal() { return Settings.dayGoal <= 0 ? "Goal per day: off" : "Goal per day: " + Settings.dayGoal; }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (doneTab) scroll = Math.max(0, Math.min(Math.max(0, BuildDiary.get().done.size() - rows()), scroll - (int) Math.signum(dy) * 2));
        return true;
    }
    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float delta) { Safe.run("your building diary", () -> draw(g, mouseX, mouseY, delta)); }

    private static String num(long n) { return String.format(java.util.Locale.ROOT, "%,d", n); }
    private static String hours(long ms) { long m = ms / 60000; return m >= 60 ? m / 60 + "h " + m % 60 + "m" : m + "m"; }
    private static String date(long day) { LocalDate d = LocalDate.ofEpochDay(day); if (Tr.lang().equals("zh")) return d.getMonthValue() + "\u6708" + d.getDayOfMonth() + "\u65e5"; return d.getDayOfMonth() + " " + Tr.t(new String[]{"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"}[d.getMonthValue() - 1]); }

    private void stat(GuiGraphics g, String value, String label, int x, int y, int w, int color) {
        g.fill(x, y, x + w, y + 28, 0x20FFFFFF);
        g.drawString(font, value, x + w / 2 - font.width(value) / 2, y + 5, color, true);
        String l = UiKit.fit(font, label, w - 4);
        g.drawString(font, l, x + w / 2 - font.width(l) / 2, y + 17, UiKit.MUTED, false);
    }

    private void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw();
        UiKit.panel(g, x - 6, 4, w + 12, height - 8, UiKit.GREEN);
        Diary d = BuildDiary.get();
        long today = BuildDiary.today();
        g.drawString(font, Tr.t("My building"), x, 9, UiKit.GOLD, true);
        String all = "All worlds together. Auto-build doesn't count.";
        if (font.width(Tr.t(all)) + 90 < w) g.drawString(font, Tr.t(all), x + w - font.width(Tr.t(all)), 9, UiKit.DIM, false);
        List<Component> tip = null;
        if (doneTab) {
            g.drawString(font, Tr.t(d.done.size() == 1 ? "1 build finished" : d.done.size() + " builds finished"), x, 26, UiKit.WHITE, true);
            int y = listTop() - 12;
            for (int i = scroll; i < Math.min(d.done.size(), scroll + rows()); i++, y += 18) {
                Diary.Done b = d.done.get(i);
                g.fill(x, y, x + w, y + 17, i % 2 == 0 ? 0x18FFFFFF : 0x0AFFFFFF);
                String r = Tr.t(num(b.blocks) + " blocks") + (b.ms > 0 ? "  ·  " + hours(b.ms) : "") + "  ·  " + date(b.day);
                g.drawString(font, r, x + w - 5 - font.width(r), y + 5, UiKit.MUTED, false);
                g.drawString(font, UiKit.fit(font, b.name, w - 20 - font.width(r)), x + 5, y + 5, UiKit.WHITE, true);
            }
            if (d.done.isEmpty()) UiKit.center(g, font, UiKit.fit(font, "Finish a build and it shows up here.", w), x + w / 2, 60, UiKit.MUTED);
        } else {
            int sw = (w - 12) / 4, y = 24;
            stat(g, num(d.blocks()), "blocks placed", x, y, sw, UiKit.WHITE);
            stat(g, hours(d.ms()), "building time", x + sw + 4, y, sw, UiKit.WHITE);
            stat(g, String.valueOf(d.done.size()), "builds finished", x + 2 * (sw + 4), y, sw, UiKit.WHITE);
            int st = d.streak(today);
            stat(g, st + (st > 0 && st == d.longestStreak() ? "!" : ""), "days in a row", x + 3 * (sw + 4), y, w - 3 * (sw + 4), st > 0 ? UiKit.GOLD : UiKit.MUTED);
            // the last 30 days
            y += 34;
            int n = 30, bot = Math.max(y + 34, height - 36 - 62), ch = bot - y - 12, bw = Math.max(3, (w - 4) / n), max = Math.max(1, Settings.dayGoal);
            for (int i = 0; i < n; i++) max = Math.max(max, d.on(today - i));
            g.drawString(font, Tr.t("Blocks per day, last 30 days"), x, y, UiKit.MUTED, false);
            String tdy = Tr.t("today: " + num(d.on(today)));
            g.drawString(font, tdy, x + w - font.width(tdy), y, UiKit.WHITE, false);
            g.fill(x, bot, x + n * bw, bot + 1, 0xFF4A4A58);
            for (int i = 0; i < n; i++) {
                long day = today - (n - 1 - i);
                int v = d.on(day), bx = x + i * bw, h = v == 0 ? 0 : Math.max(2, (int) ((long) v * ch / max));
                boolean hov = mouseX >= bx && mouseX < bx + bw && mouseY >= y + 10 && mouseY <= bot;
                if (hov) { g.fill(bx, y + 11, bx + bw - 1, bot, 0x20FFFFFF); tip = new ArrayList<>(); tip.add(Component.literal(date(day) + ": " + Tr.t(num(v) + " blocks"))); }
                boolean hit = Settings.dayGoal > 0 && v >= Settings.dayGoal;
                g.fill(bx, bot - h, bx + bw - 1, bot, hit ? UiKit.GOLD : day == today ? UiKit.GREEN : UiKit.BAR_BUILD);
            }
            if (Settings.dayGoal > 0) { int gy = bot - (int) ((long) Settings.dayGoal * ch / max); for (int q = x; q < x + n * bw; q += 6) g.fill(q, gy, q + 3, gy + 1, UiKit.GOLD); }
            // next milestone, best day, most used blocks
            int ty = bot + 5, goal = d.nextGoal();
            String m = goal == 0 ? "A million blocks. Wow!" : "Next: " + num(goal) + " blocks  (" + num(goal - d.blocks()) + " to go)";
            g.drawString(font, UiKit.fit(font, m, w / 2), x, ty, UiKit.GOLD, false);
            long best = d.bestDay();
            if (best >= 0) { String b = UiKit.fit(font, "Best day: " + num(d.on(best)) + " on " + date(best), w / 2 - 6); g.drawString(font, b, x + w - font.width(b), ty, UiKit.TEXT, false); }
            ty += 13;
            g.drawString(font, Tr.t("Most used:"), x, ty + 4, UiKit.MUTED, false);
            int ix = x + font.width(Tr.t("Most used:")) + 8;
            for (Map.Entry<String, Integer> e : d.top(8)) {
                net.minecraft.world.item.ItemStack icon = Materials.stackFor(e.getKey());
                if (icon.isEmpty()) continue;
                String c = e.getValue() >= 1000 ? e.getValue() / 1000 + "k" : String.valueOf(e.getValue());
                if (ix + 20 + font.width(c) > x + w) break;
                g.renderItem(icon, ix, ty);
                g.drawString(font, c, ix + 18, ty + 4, UiKit.TEXT, false);
                if (mouseX >= ix && mouseX < ix + 18 && mouseY >= ty && mouseY < ty + 16) { tip = new ArrayList<>(); tip.add(Component.literal(icon.getHoverName().getString() + ": " + num(e.getValue()))); }
                ix += 26 + font.width(c);
            }
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tip != null) V.tooltip(g, font, tip, mouseX, mouseY);
    }
}
