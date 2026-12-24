package dev.buildblueprint.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The few Minecraft calls that changed between versions. One copy of this file per version (src/compat/<version>). */
public final class Mc {
    private Mc() {}
    public static Screen screen() { return Minecraft.getInstance().gui.screen(); }
    public static void setScreen(Screen s) { Minecraft.getInstance().gui.setScreen(s); }
    public static InputConstants.Type keyboard() { return InputConstants.Type.KEYBOARD; }
    /** Is this keyboard key held down right now? (26.3 asks with just the key.) */
    public static boolean keyDown(int key) { return InputConstants.isKeyDown(key); }

    /** Shows or hides a button or text box. */
    public static void show(net.minecraft.client.gui.components.AbstractWidget w, boolean on) { w.visible = on; }
    /** Plays a menu sound. */
    public static void uiSound(Object ev, float pitch, float vol) {
        net.minecraft.sounds.SoundEvent s = ev instanceof net.minecraft.core.Holder<?> x ? (net.minecraft.sounds.SoundEvent) x.value() : (net.minecraft.sounds.SoundEvent) ev;
        net.minecraft.client.Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(s, pitch, vol));
    }

    /** Adds a corner panel to the HUD, drawn just under the chat (26.4's HUD elements lost the delta argument). */
    public static void hud(net.minecraft.resources.Identifier id, java.util.function.Consumer<net.minecraft.client.gui.GuiGraphicsExtractor> draw) {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CHAT, id, (g, delta) -> draw.accept(g));
    }
    /** Draws on top of a screen after it is drawn (26.4's screen event lost the mouse and delta arguments). */
    public static void afterScreenDraw(net.minecraft.client.gui.screens.Screen screen, java.util.function.BiConsumer<net.minecraft.client.gui.screens.Screen, net.minecraft.client.gui.GuiGraphicsExtractor> draw) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((sc, g, mx, my, d) -> draw.accept(sc, g));
    }
    /** Blocks inside a shulker box (or another box item) you carry: they count as yours. */
    public static void containerItems(net.minecraft.world.item.ItemStack st, java.util.function.BiConsumer<String, Integer> out) {
        net.minecraft.world.item.component.ItemContainerContents c = st.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (c == null) return;
        for (Object o : c.nonEmptyItems()) {   // 26.x: ItemStackTemplate (the game isn't obfuscated, so its methods can be looked up by name)
            net.minecraft.world.item.ItemStack in = stackOf(o);
            if (!in.isEmpty()) out.accept(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(in.getItem()).toString(), in.getCount());
        }
    }

    private static net.minecraft.world.item.ItemStack stackOf(Object o) {
        if (o instanceof net.minecraft.world.item.ItemStack s) return s;
        for (String m : new String[]{"create", "toStack", "asStack", "copy"}) {
            try { Object r = o.getClass().getMethod(m).invoke(o); if (r instanceof net.minecraft.world.item.ItemStack s) return s; } catch (ReflectiveOperationException | RuntimeException ignored) {}
        }
        try {   // a record of (item, count, ...)
            Object item = o.getClass().getMethod("item").invoke(o);
            if (item instanceof net.minecraft.core.Holder<?> h) item = h.value();
            int n = ((Number) o.getClass().getMethod("count").invoke(o)).intValue();
            if (item instanceof net.minecraft.world.item.Item it) return new net.minecraft.world.item.ItemStack(it, n);
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return net.minecraft.world.item.ItemStack.EMPTY;
    }
    /** A sign's text, front lines then back lines; null if it isn't a sign. */
    public static String[] signLines(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity)) return null;
        net.minecraft.world.level.block.entity.SignBlockEntity s = (net.minecraft.world.level.block.entity.SignBlockEntity) be;
        net.minecraft.world.level.block.entity.SignTextSlot[] sides = net.minecraft.world.level.block.entity.SignTextSlot.values();   // front, back
        String[] out = new String[8];
        for (int side = 0; side < 2; side++) {
            java.util.List<net.minecraft.network.chat.Component> m = s.getText(sides[Math.min(side, sides.length - 1)]).getMessages(false);
            for (int i = 0; i < 4; i++) out[side * 4 + i] = i < m.size() ? m.get(i).getString() : "";
        }
        return out;
    }

    /** The mouse on a screen this big: {x, y, 1 when the left button is down}. */
    public static double[] mouse(int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        return new double[]{mc.mouseHandler.xpos() * w / Math.max(1, mc.getWindow().getScreenWidth()), mc.mouseHandler.ypos() * h / Math.max(1, mc.getWindow().getScreenHeight()), mc.mouseHandler.isLeftPressed() ? 1 : 0};
    }
}
