package net.fabricmc.fabric.api.client.rendering.v1.hud;

import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;

/** Stand-in for Fabric's names of the vanilla HUD parts (only the ones the mod uses), 26.4+. */
public final class VanillaHudElements {
    private VanillaHudElements() {}
    public static final Identifier CHAT = VanillaHudLayers.CHAT;
}
