package dev.buildblueprint.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Build with friends > Invite & join on this server > Weekly challenge (servers with the 1.12.0 server part): one of
 * the server builds is this week's challenge. Get it, place it and build it: the leaderboard shows how far everyone
 * got, and who finished first. A new build every Monday.
 */
public class ChallengeScreen extends BBScreen {
    private final Screen parent;
    private String msg = "";
    private int wait;

    public ChallengeScreen(Screen parent) { super(Component.literal(Tr.t("Weekly challenge"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }

    private int pw() { return Math.min(340, width - 20); }
    private int px() { return (width - pw()) / 2; }

    @Override protected void init() {
        SyncClient.askChallenge();
        int x = px(), w = pw();
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Get the build", w - 8)), b -> msg = SyncClient.getChallenge()).bounds(x, 76, w, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Puts this week's build in your Saved builds. Load it, place it and build it: the blocks you place count.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", 100 - 8)), b -> onClose()).bounds(width / 2 - 50, height - 28, 100, 20).build());
    }

    @Override public void tick() {
        if (++wait % 100 == 0) SyncClient.askChallenge();   // the leaderboard moves while you look at it
        String note = SyncClient.takeNote();
        if (!note.isEmpty()) msg = note;
    }

    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float delta) { Safe.run("the weekly challenge", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw();
        UiKit.panel(g, x - 8, 14, w + 16, height - 50, UiKit.CYAN);
        String file = SyncClient.challengeFile();
        g.drawString(font, Tr.t("Weekly challenge"), x, 22, UiKit.GOLD, true);
        g.drawString(font, Tr.t(UiKit.fit(font, SyncClient.challengeWeek(), 80)), x + w - font.width(Tr.t(UiKit.fit(font, SyncClient.challengeWeek(), 80))), 22, UiKit.MUTED, false);
        if (file.isEmpty()) { UiKit.center(g, font, "No challenge this week: the server has no server builds yet.", width / 2, 60, UiKit.MUTED); super.extractRenderState(g, mouseX, mouseY, delta); return; }
        g.drawString(font, Tr.t(UiKit.fit(font, "This week: " + SyncClient.galleryName(file), w)), x, 40, UiKit.WHITE, true);
        g.drawString(font, Tr.t(UiKit.fit(font, "Build it in your world. The first to finish tops the board.", w)), x, 54, UiKit.TEXT, false);
        int y = 106;
        g.drawString(font, Tr.t("Leaderboard"), x, y, UiKit.GOLD, false);
        y += 13;
        List<String[]> board = SyncClient.challengeBoard();
        if (board.isEmpty()) { g.drawString(font, Tr.t(UiKit.fit(font, "Nobody has started yet. Be the first!", w)), x, y, UiKit.MUTED, false); y += 12; }
        int rows = Math.max(1, (height - 60 - y) / 12 - 1);
        for (int i = 0; i < Math.min(rows, board.size()); i++, y += 12) {
            String[] r = board.get(i);
            boolean done = "1".equals(r[2]);
            g.fill(x, y - 2, x + w, y + 10, i % 2 == 0 ? 0x14FFFFFF : 0x00000000);
            g.drawString(font, (i + 1) + ".", x + 2, y, i == 0 ? UiKit.GOLD : UiKit.MUTED, false);
            g.drawString(font, UiKit.fit(font, r[0], w - 110), x + 22, y, UiKit.WHITE, false);
            String res = Tr.t(done ? "finished!" : r[1] + "%");
            g.drawString(font, res, x + w - font.width(res) - 4, y, done ? UiKit.GREEN : UiKit.TEXT, false);
            int bx = x + w - 90, bw = 40;   // a little bar
            g.fill(bx, y + 2, bx + bw, y + 6, 0x40FFFFFF);
            g.fill(bx, y + 2, bx + bw * Math.min(100, parse(r[1])) / 100, y + 6, done ? UiKit.GREEN : 0xFF6FB7FF);
        }
        int place = SyncClient.challengePlace();
        String me = place == 0 ? "You're not on the board yet: place the build and start building." : "You: place " + place + ", " + SyncClient.challengePercent() + "% done";
        g.drawString(font, Tr.t(UiKit.fit(font, me, w)), x, height - 58, UiKit.CYAN, false);
        if (!msg.isEmpty()) UiKit.center(g, font, msg, width / 2, height - 44, msg.startsWith("Saved") ? UiKit.GREEN : UiKit.ORANGE);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private static int parse(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; } }
}
