package dev.buildblueprint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** "Move the list" (Settings): drag the corner list anywhere on the screen, for example out from under a minimap. */
public class HudMoveScreen extends BbScreen {
    private final Screen parent;
    private boolean drag;
    private double offX, offY;

    public HudMoveScreen(Screen parent) { super(Component.literal(Tr.t("Move the list"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        int bw = Math.min(110, (width - 20) / 2);
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back to the corner", bw - 8)), b -> Settings.hudX = -1).bounds(width / 2 - bw - 2, height / 2 + 14, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Done", bw - 8)), b -> onClose()).bounds(width / 2 + 2, height / 2 + 14, bw, 20).build());
    }
    @Override public void onClose() { Settings.save(); Mc.setScreen(parent); }

    private float sc() { return Settings.hudScale / 100f; }
    /** The list's box on this screen: x, y, width, height. */
    private double[] box() {
        int[] at = HudModule.spot(width, height);
        return new double[]{(at[0] - 3) * sc(), (at[1] - 3) * sc(), HudModule.boxW() * sc(), HudModule.boxH() * sc()};
    }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        drag = false;
        if (super.mouseClicked(e, dbl)) return true;
        double[] b = box();
        if (e.x() < b[0] || e.y() < b[1] || e.x() > b[0] + b[2] || e.y() > b[1] + b[3]) return false;
        drag = true; offX = e.x() - b[0]; offY = e.y() - b[1];
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!drag) return super.mouseDragged(e, dx, dy);
        double[] b = box();
        double roomX = Math.max(1, width - b[2] - 2 * sc()), roomY = Math.max(1, height - b[3] - 2 * sc());
        Settings.hudX = (int) Math.round(Math.max(0, Math.min(1, (e.x() - offX - sc()) / roomX)) * 1000);
        Settings.hudY = (int) Math.round(Math.max(0, Math.min(1, (e.y() - offY - sc()) / roomY)) * 1000);
        return true;
    }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("moving the list", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        double[] b = box();
        int x = (int) b[0], y = (int) b[1], w = (int) b[2], h = (int) b[3];
        g.fill(x, y, x + w, y + h, drag ? 0xE0302060 : 0xE0201440);
        g.fill(x, y, x + w, y + 1, UiKit.GOLD); g.fill(x, y + h - 1, x + w, y + h, UiKit.GOLD);
        g.fill(x, y, x + 1, y + h, UiKit.GOLD); g.fill(x + w - 1, y, x + w, y + h, UiKit.GOLD);
        UiKit.center(g, font, UiKit.fit(font, "Corner list", w - 4), x + w / 2, y + h / 2 - 4, UiKit.WHITE);
        UiKit.center(g, font, "Drag the box to where you want the list", width / 2, height / 2 - 4, UiKit.WHITE);
        drawWidgets(g, mouseX, mouseY, delta);
    }
}
