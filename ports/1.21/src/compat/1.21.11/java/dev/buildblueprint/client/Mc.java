package dev.buildblueprint.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Small helpers for calls that differ between Minecraft versions. */
public final class Mc {
    private Mc() {}
    public static Screen screen() { return Minecraft.getInstance().screen; }
    public static void setScreen(Screen s) { Minecraft.getInstance().setScreen(s); }
    public static InputConstants.Type keyboard() { return InputConstants.Type.values()[0]; /* KEYSYM */ }

    /** The mouse on a screen this big: {x, y, 1 when the left button is down}. */
    public static double[] mouse(int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        return new double[]{mc.mouseHandler.xpos() * w / Math.max(1, mc.getWindow().getScreenWidth()), mc.mouseHandler.ypos() * h / Math.max(1, mc.getWindow().getScreenHeight()), mc.mouseHandler.isLeftPressed() ? 1 : 0};
    }
}
