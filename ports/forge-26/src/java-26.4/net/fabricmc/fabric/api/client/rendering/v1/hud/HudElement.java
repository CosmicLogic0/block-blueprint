package net.fabricmc.fabric.api.client.rendering.v1.hud;

/** Stand-in for Fabric's HUD element as it is from 26.4: one draw call without the delta. */
@FunctionalInterface
public interface HudElement { void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g); }
