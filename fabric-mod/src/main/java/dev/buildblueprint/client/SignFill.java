package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Session;
import java.lang.reflect.Field;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/**
 * Writes the text of a build's signs: when the game opens the sign you just placed for typing, and the build has text for
 * that sign, the lines are filled in and the screen closes, just as if you typed them. Front side only (that's the side
 * the game opens). On versions whose sign screen keeps its lines somewhere else (1.15) nothing happens and you type them.
 */
public final class SignFill {
    private SignFill() {}

    private static Object lastScreen;

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("filling in a sign", () -> tick(mc))); }

    private static void tick(Minecraft mc) {
        Screen sc = Mc.screen();
        if (sc == lastScreen) return;
        lastScreen = sc;
        Session s = BuildBlueprintClient.SESSION;
        if (sc == null || !Settings.signFill || mc.level == null || !s.loaded() || !s.locked || s.blueprint().details.isEmpty()) return;
        // found by type, not by name: the names are scrambled on older Fabric versions
        SignBlockEntity sign = null; String[] lines = null;
        for (Class<?> c = sc.getClass(); c != null && c != Screen.class && c != Object.class; c = c.getSuperclass())
            for (Field f : c.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    if (SignBlockEntity.class.isAssignableFrom(f.getType())) { f.setAccessible(true); sign = (SignBlockEntity) f.get(sc); }
                    else if (f.getType() == String[].class) { f.setAccessible(true); String[] v = (String[]) f.get(sc); if (v != null && v.length == 4) lines = v; }
                } catch (Throwable ignored) { return; }
            }
        if (sign == null || lines == null) return;
        for (String l : lines) if (l != null && !l.isEmpty()) return;   // it already has text: you're changing it yourself
        BlockPos p = sign.getBlockPos();
        Blueprint.Detail d = s.blueprint().detailAt(p.getX() - s.ox, p.getY() - s.oy, p.getZ() - s.oz);
        if (d == null || !Blueprint.Detail.SIGN.equals(d.kind)) return;
        boolean any = false;
        for (int i = 0; i < 4; i++) { lines[i] = i < d.lines.length && d.lines[i] != null ? d.lines[i] : ""; any |= !lines[i].isEmpty(); }
        if (!any) return;   // only the back has text
        Mc.setScreen(null);   // closing the screen sends the lines, like pressing Done
        Chat.bar("Wrote the sign for you" + (d.lines.length > 4 ? "  ·  its back has text too: right-click the back" : ""));
    }
}
