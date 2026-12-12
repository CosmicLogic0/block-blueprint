package dev.buildblueprint.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for the mod's screens: the draw call changed in 26.4, so screens draw in drawScreen() and call drawWidgets() for the buttons. */
public abstract class BbScreen extends Screen {
    protected BbScreen(Component title) { super(title); }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { drawScreen(g, mouseX, mouseY, delta); }
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { drawWidgets(g, mouseX, mouseY, delta); }
    protected final void drawWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { super.extractRenderState(g, mouseX, mouseY, delta); }
}
