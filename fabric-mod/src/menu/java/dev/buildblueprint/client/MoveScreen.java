package dev.buildblueprint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** "Move to" (build menu, before a build is placed): type the exact X, Y and Z of the build's lowest corner. */
public class MoveScreen extends BbScreen {
    private final Screen parent;
    private final EditBox[] box = new EditBox[3];
    private String err = "";

    public MoveScreen(Screen parent) { super(Component.literal(Tr.t("Move to"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }
    private int x0() { return width / 2 - 110; }
    private int y0() { return Math.max(10, height / 2 - 60); }

    @Override protected void init() {
        var s = BuildBlueprintClient.SESSION;
        int[] at = {s.ox, s.oy, s.oz};
        String[] name = {"X", "Y", "Z"};
        for (int i = 0; i < 3; i++) {
            String was = box[i] == null ? String.valueOf(at[i]) : box[i].getValue();
            box[i] = new EditBox(font, x0() + 16 + i * 74, y0() + 42, 54, 18, Component.literal(name[i]));
            box[i].setMaxLength(9);
            box[i].setValue(was);
            addRenderableWidget(box[i]);
        }
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Move it", 98)), b -> go()).bounds(x0(), y0() + 88, 106, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", 98)), b -> onClose()).bounds(x0() + 112, y0() + 88, 106, 20).build());
    }

    private void go() {
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || s.locked) { onClose(); return; }
        int[] v = new int[3];
        for (int i = 0; i < 3; i++) {
            try { v[i] = Integer.parseInt(box[i].getValue().trim()); } catch (NumberFormatException e) { err = "Type whole numbers, like -120"; return; }
            if (Math.abs(v[i]) > 30_000_000) { err = "That's outside the world"; return; }
        }
        s.mark();
        s.put(v[0], v[1], v[2]);
        SessionStore.dirty();
        Materials.refresh();
        Mc.setScreen(null);
        Chat.bar("Moved to " + v[0] + ", " + v[1] + ", " + v[2]);
    }

    @Override public boolean keyPressed(KeyEvent e) {
        if (e.key() == 257 || e.key() == 335) { go(); return true; }   // Enter
        return super.keyPressed(e);
    }
    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the move screen", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = x0(), y = y0();
        UiKit.panel(g, x - 22, y - 8, 264, 124, UiKit.GOLD);
        UiKit.center(g, font, "Move the build to", width / 2, y, UiKit.GOLD);
        UiKit.center(g, font, "The corner with the lowest X, Y and Z goes here.", width / 2, y + 14, UiKit.MUTED);
        UiKit.center(g, font, "You are at " + PlayerInfo.x() + ", " + PlayerInfo.y() + ", " + PlayerInfo.z(), width / 2, y + 26, UiKit.MUTED);
        String[] name = {"X", "Y", "Z"};
        for (int i = 0; i < 3; i++) g.text(font, name[i], x + 6 + i * 74, y + 47, UiKit.WHITE, true);
        if (!err.isEmpty()) UiKit.center(g, font, err, width / 2, y + 70, UiKit.ORANGE);
        drawWidgets(g, mouseX, mouseY, delta);
    }
}
