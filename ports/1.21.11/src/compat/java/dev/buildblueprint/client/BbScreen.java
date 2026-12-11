package dev.buildblueprint.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for the mod's screens: screens draw in drawScreen() and call drawWidgets() for the buttons. */
public abstract class BbScreen extends Screen {
    protected BbScreen(Component title) { super(title); }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) { drawScreen(g, mouseX, mouseY, delta); }
    protected void drawScreen(GuiGraphics g, int mouseX, int mouseY, float delta) { drawWidgets(g, mouseX, mouseY, delta); }
    protected final void drawWidgets(GuiGraphics g, int mouseX, int mouseY, float delta) { super.render(g, mouseX, mouseY, delta); }
}
