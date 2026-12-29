package dev.buildblueprint.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** "Quick setup" (Settings): three ready-made sets of settings, for people who don't want to go through all of them. */
public class SetupScreen extends BBScreen {
    private final Screen parent;
    private static final String[][] SETS = {
            {"Simple", "Just the ghost blocks, the next block and a short list.", "The right block jumps into your hand by itself. Good for kids and new players."},
            {"The usual", "The mod's own settings.", "Timer, key hints, arrow to your build, and boxes on every spot for the block you hold."},
            {"Everything", "Every helper on.", "Also raw materials, a map of the layer and scaffold hints."},
    };

    public SetupScreen(Screen parent) { super(Component.literal(Tr.t("Quick setup"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }
    private int pw() { return Math.min(380, width - 16); }
    private int px() { return (width - pw()) / 2; }
    private int top() { return Math.max(34, height / 2 - 78); }

    @Override protected void init() {
        for (int i = 0; i < SETS.length; i++) {
            final int k = i;
            addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, SETS[i][0], 82)), b -> {
                Settings.setup(k); Materials.refresh();
                Mc.setScreen(parent == null ? null : new SettingsScreen(null));
                Chat.bar("Quick setup: " + SETS[k][0]);
            }).bounds(px() + 4, top() + i * 42 + 9, 90, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", 92)), b -> onClose()).bounds(width / 2 - 50, top() + 3 * 42 + 22, 100, 20).build());
    }
    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphics g, int mouseX, int mouseY, float delta) { Safe.run("quick setup", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = px(), w = pw(), y = top();
        UiKit.panel(g, x - 6, y - 26, w + 12, 3 * 42 + 72, UiKit.GOLD);
        UiKit.center(g, font, "Quick setup", width / 2, y - 18, UiKit.GOLD);
        for (int i = 0; i < SETS.length; i++) {
            g.fill(x, y + i * 42, x + w, y + i * 42 + 38, 0x18FFFFFF);
            g.drawString(font, Tr.t(UiKit.fit(font, SETS[i][1], w - 106)), x + 102, y + i * 42 + 5, UiKit.WHITE, true);
            int ly = y + i * 42 + 17;
            for (String line : lines(SETS[i][2], w - 106)) { g.drawString(font, line, x + 102, ly, UiKit.MUTED, false); ly += 9; if (ly > y + i * 42 + 30) break; }
        }
        UiKit.center(g, font, UiKit.fit(font, "Your colors, sounds and where the list sits stay as they are.", w), width / 2, y + 3 * 42 + 5, UiKit.DIM);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
    /** The text (translated) cut into lines that fit. */
    private java.util.List<String> lines(String s, int w) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String line = "";
        for (String word : Tr.t(s).split(" ")) {
            if (!line.isEmpty() && font.width(line + " " + word) > w) { out.add(line); line = word; } else line = line.isEmpty() ? word : line + " " + word;
        }
        if (!line.isEmpty()) out.add(line);
        return out;
    }
}
