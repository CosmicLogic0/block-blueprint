package dev.buildblueprint.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Co-op: build one blueprint together. Copy a code for your friends (it puts the build in this exact spot for them),
 * then everyone picks how many builders there are and which one they are. Each player only sees and counts their own part.
 */
public class CoopScreen extends BBScreen {
    private final Screen parent;
    private String msg = "";
    private Button builders, me, splitBtn;

    public CoopScreen(Screen parent) { super(Component.literal(Tr.t("Build with friends"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }

    private int pw() { return Math.min(340, width - 20); }
    private int px() { return (width - pw()) / 2; }

    @Override protected void init() {
        int x = px(), w = pw(), y = 50;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Copy co-op code", w - 8)), b -> copy()).bounds(x, y + 22, w, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Send this code to your friends. They paste it in Saved builds > Paste, and the build appears in this exact spot for them too.")))).build());
        int half = (w - 4) / 2;
        builders = addRenderableWidget(Button.builder(Component.literal(Tr.t("")), b -> { int p = Coop.parts >= 4 ? 1 : Coop.parts + 1; Coop.set(p, Math.min(Coop.me, p)); after(); })
                .bounds(x, y + 82, half, 20).tooltip(Tooltip.create(Component.literal(Tr.t("How many people build it. Everyone should pick the same number.")))).build());
        me = addRenderableWidget(Button.builder(Component.literal(Tr.t("")), b -> { Coop.set(Coop.parts, Coop.me == 0 ? 1 : Coop.me >= Coop.parts ? 0 : Coop.me + 1); after(); })
                .bounds(x + half + 4, y + 82, w - half - 4, 20).tooltip(Tooltip.create(Component.literal(Tr.t("Which builder you are. Each friend picks a different number. Or be the gatherer: you see the whole build and fetch the blocks for everyone.")))).build());
        splitBtn = addRenderableWidget(Button.builder(Component.literal(Tr.t("")), b -> { Coop.split = Coop.split == 0 ? 1 : 0; after(); })
                .bounds(x, y + 106, w, 20).tooltip(Tooltip.create(Component.literal(Tr.t("Side by side: each builder gets a strip of the build. Floors: each builder gets some layers, bottom to top, with about the same number of blocks. Everyone should pick the same.")))).build());
        if (SyncClient.available()) {   // the server has the Build Blueprint server part: invite and join in game
            int n = SyncClient.invites().size() + SyncClient.others().size();
            addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, n > 0 ? "Invite & join on this server (" + n + ")" : "Invite & join on this server", w - 8)), b -> Mc.setScreen(new ServerScreen(this))).bounds(x, y + 164, w, 20)
                    .tooltip(Tooltip.create(Component.literal(Tr.t("Invite players on this server to your build, or join theirs - no code to send.")))).build());
        }
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Done", 100 - 8)), b -> onClose()).bounds(width / 2 - 50, height - 28, 100, 20).build());
        labels();
    }

    private void labels() {
        builders.setMessage(Component.literal(Tr.t("Builders: " + (Coop.on() ? String.valueOf(Coop.parts) : "just me"))));
        me.setMessage(Component.literal(Tr.t(!Coop.on() ? "I'm builder -" : Coop.me == 0 ? "I'm the gatherer" : "I'm builder " + Coop.me)));
        me.active = Coop.on();
        splitBtn.setMessage(Component.literal(Tr.t(Coop.split == 1 ? "Split: floors (bottom to top)" : "Split: side by side")));
        splitBtn.active = Coop.on();
    }
    private void after() { labels(); Materials.refresh(); SessionStore.dirty(); }

    private void copy() {
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) { msg = "Load a build first."; return; }
        if (!s.locked) { msg = "Place the build first (Delete), so friends get it in the same spot."; return; }
        String code = "BBCOOP:" + s.ox + "," + s.oy + "," + s.oz + "," + Math.max(1, Coop.parts) + "," + Coop.split + " " + Copier.appCode(s.blueprint());
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(code);
        msg = "Copied! Send it to your friends.";
    }

    /** Puts a friend's co-op build in their exact spot, placed, then opens this screen to pick your part. */
    static void joinCoop(String code) {
        try {
            int[] coop = parseHeader(code);
            String data = SavedBuilds.parsePasted(code);
            dev.buildblueprint.core.Blueprint cb = dev.buildblueprint.core.BlueprintCodec.decode(data);
            boolean known = false;
            for (SavedBuilds.Entry be : SavedBuilds.list()) if (be.data().equals(data)) known = true;
            if (!known) SavedBuilds.save(cb.name == null || cb.name.trim().isEmpty() ? "Co-op build" : cb.name, data);
            if (!SessionStore.makeRoom()) return;
            BuildBlueprintClient.SESSION.restore(cb, coop[0], coop[1], coop[2], 0, true);
            Coop.set(coop[3], 1);
            Coop.split = coop[4];
            Materials.refresh(); SessionStore.dirty();
            Chat.ok("Co-op build placed where your friend has it. Pick which builder you are.");
            Mc.setScreen(new CoopScreen(null));
        } catch (Exception e) { Chat.err("Couldn't load that build: " + e.getMessage()); }
    }

    /** Paste side: "BBCOOP:x,y,z,parts[,split] BB1:..." -> {x, y, z, parts, split}, or null if it isn't a co-op code. */
    static int[] parseHeader(String text) {
        if (text == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("BBCOOP:(-?\\d+),(-?\\d+),(-?\\d+),(\\d+)(?:,(\\d))?").matcher(text);
        if (!m.find()) return null;
        return new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)), m.group(5) == null ? 0 : Math.min(1, Integer.parseInt(m.group(5)))};
    }

    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float delta) { Safe.run("the co-op screen", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), y = 50;
        UiKit.panel(g, x - 8, 14, w + 16, SyncClient.available() ? 230 : 192, UiKit.CYAN);
        g.drawString(font, Tr.t("Build with friends"), x, 22, UiKit.GOLD, true);
        g.drawString(font, Tr.t("1. Send them the build. It appears in this exact spot."), x, y + 8, UiKit.TEXT, false);
        g.drawString(font, Tr.t("2. Split the work. Everyone picks the same number of"), x, y + 52, UiKit.TEXT, false);
        g.drawString(font, Tr.t("   builders, and a different builder number."), x, y + 64, UiKit.TEXT, false);
        var s = BuildBlueprintClient.SESSION;
        String part = Coop.gatherer() ? "You're the gatherer: you see the whole build and everyone's shopping list." : Coop.on() && s.loaded() ? "You build " + Coop.where(s.blueprint()) + ". You only see your part." : "Everyone sees the whole build.";
        g.drawString(font, Tr.t(UiKit.fit(font, part, w)), x, y + 134, UiKit.CYAN, false);
        if (!msg.isEmpty()) UiKit.center(g, font, msg, width / 2, y + 150, msg.startsWith("Copied") ? UiKit.GREEN : UiKit.ORANGE);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
}
