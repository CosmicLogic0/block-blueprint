package dev.buildblueprint.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.buildblueprint.core.KeyLogic;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Keyboard controls, all rebindable in Options > Controls > Key Binds > Build Blueprint.
 * Defaults: Up = forward, Down = back, Left/Right = sideways, = / - = up / down (also Ctrl+Up / Ctrl+Down),
 *           Page Down = rotate 90 degrees, Page Up = menus, Home / End = layer up / down, Insert = copy corner,
 *           Delete = place / unlock, Shift + arrows = move 5 blocks, Alt + arrows = shrink the copy box.
 * The keys you hold (Ctrl, Shift, Alt) aren't bound by default: Minecraft already uses them for sprint and sneak, and
 * in some versions two bindings on one key means only one of them works. Not set = the usual key; set one to use it.
 * Held keys are read straight from the keyboard for the same reason.
 * While copying a build (Insert), the arrows shape the copy box instead and Page Down stretches it to the block you look at.
 * H hides / shows the ghost blocks, K the corner list, N finds the next block. Undo / redo not set = Ctrl+Z / Ctrl+Y.
 * The ids start with a_, b_, ... so Minecraft lists them in this order.
 */
public final class KeysModule {
    private KeysModule() {}

    private static final String CATEGORY = "key.category.buildblueprint.main";
    private static KeyMapping left, right, forward, back, vertical, rotate, menu, layerUp, layerDown, copy, place, up, down, fast, shrink, ghosts, list, find, undo, redo, feet;
    private static final int REPEAT_DELAY = 8, REPEAT_EVERY = 2; // ticks: holding a key keeps moving it
    private static final int[] held = new int[9];
    private static int nameTick = 0;

    private static KeyMapping reg(String id, int key) {
        return KeyBindingHelper.registerKeyBinding(V.key("key.buildblueprint." + id, key));
    }

    /** A key with nothing set (the player can set one). Built from Minecraft's own "no key", which changed in 26.3. */
    private static KeyMapping regNone(String id) {
        return KeyBindingHelper.registerKeyBinding(V.key("key.buildblueprint." + id, -1));
    }

    private static boolean unset(String save) { return save.equals(InputConstants.UNKNOWN.getName()) || save.endsWith(".unknown"); }

    public static void init() {
        forward = reg("a_forward", org.lwjgl.glfw.GLFW.GLFW_KEY_UP);
        back = reg("b_back", org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN);
        left = reg("c_left", org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT);
        right = reg("d_right", org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT);
        vertical = regNone("e_hold_vertical");   // not set = Ctrl (a new id, so the old Ctrl binding that clashed with Sprint is gone)
        rotate = reg("f_rotate", org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN);
        menu = reg("g_menu", org.lwjgl.glfw.GLFW.GLFW_KEY_B);   // B for Blueprint: every keyboard has it (laptops often have no Page Up). Players who set it before keep theirs
        layerUp = reg("h_layer_up", org.lwjgl.glfw.GLFW.GLFW_KEY_HOME);
        layerDown = reg("i_layer_down", org.lwjgl.glfw.GLFW.GLFW_KEY_END);
        copy = reg("j_copy", org.lwjgl.glfw.GLFW.GLFW_KEY_INSERT);
        place = reg("k_place", org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE);
        up = reg("l_up", org.lwjgl.glfw.GLFW.GLFW_KEY_EQUAL);
        down = reg("m_down", org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS);
        fast = regNone("n_fast");       // not set = Shift
        shrink = regNone("o_shrink");   // not set = Alt
        ghosts = reg("p_ghosts", org.lwjgl.glfw.GLFW.GLFW_KEY_H);
        list = reg("q_list", org.lwjgl.glfw.GLFW.GLFW_KEY_K);
        find = reg("r_find", org.lwjgl.glfw.GLFW.GLFW_KEY_N);
        undo = regNone("s_undo");       // not set = Ctrl+Z
        redo = regNone("t_redo");       // not set = Ctrl+Y
        feet = reg("u_feet", org.lwjgl.glfw.GLFW.GLFW_KEY_U);
        Modules.menuKey = menu;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("keys", () -> tick(mc)));
    }

    /** True on the tick the key is pressed, then repeatedly while it stays held. */
    private static boolean pulse(int slot, KeyMapping k) {
        boolean clicked = false;
        while (k.consumeClick()) clicked = true;
        if (!k.isDown()) { held[slot] = 0; return false; }
        int t = held[slot]++;
        return clicked || (t >= REPEAT_DELAY && (t - REPEAT_DELAY) % REPEAT_EVERY == 0);
    }

    /** Is this keyboard key held down right now (straight from the keyboard)? */
    private static boolean down(int key) { long w = org.lwjgl.glfw.GLFW.glfwGetCurrentContext(); return w != 0L && org.lwjgl.glfw.GLFW.glfwGetKey(w, key) == org.lwjgl.glfw.GLFW.GLFW_PRESS; }

    /** Is this key held right now? Not set = either of the two usual keys (left/right Ctrl, Shift or Alt). */
    private static boolean hold(KeyMapping k, int usual1, int usual2) {
        String save = k.saveString();
        if (unset(save)) return down(usual1) || down(usual2);
        InputConstants.Key key = InputConstants.getKey(save);
        if (key.getType() == InputConstants.Type.MOUSE) return k.isDown();
        return (key.getValue() >= 0 && down(key.getValue())) || k.isDown();
    }

    private static String name(KeyMapping k, String usual) {
        String save = k.saveString();
        return unset(save) ? (usual != null ? usual : "not set") : KeyLogic.pretty(save);
    }

    /** Keeps the key hints on screen showing the keys as they're set now. */
    private static void names() {
        KeyNames.forward = name(forward, null); KeyNames.back = name(back, null); KeyNames.left = name(left, null); KeyNames.right = name(right, null);
        KeyNames.up = name(up, null); KeyNames.down = name(down, null); KeyNames.vertical = name(vertical, "Ctrl");
        KeyNames.rotate = name(rotate, null); KeyNames.menu = name(menu, null); KeyNames.layerUp = name(layerUp, null); KeyNames.layerDown = name(layerDown, null);
        KeyNames.copy = name(copy, null); KeyNames.place = name(place, null); KeyNames.fast = name(fast, "Shift"); KeyNames.shrink = name(shrink, "Alt");
        KeyNames.ghosts = name(ghosts, null); KeyNames.list = name(list, null); KeyNames.find = name(find, null); KeyNames.undo = name(undo, "Ctrl + Z"); KeyNames.redo = name(redo, "Ctrl + Y"); KeyNames.feet = name(feet, null);
    }

    private static boolean ctrl() { return hold(vertical, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL); }
    private static boolean shift() { return hold(fast, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT); }
    private static boolean alt() { return hold(shrink, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_ALT, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_ALT); }

    private static boolean zWas, yWas, fWas;

    private static dev.buildblueprint.core.Session s0() { return BuildBlueprintClient.SESSION; }

    /** True when this key was pressed since the last tick. */
    private static boolean hit(KeyMapping k) { boolean c = false; while (k.consumeClick()) c = true; return c; }

    private static void tick(Minecraft mc) {
        if (nameTick++ % 20 == 0) Safe.run("key names", KeysModule::names);
        if (nameTick == 1) Safe.run("held keys", () -> { boolean ignored = shift(); });   // reads them once, so a problem shows up early
        if (mc.player == null) return;
        boolean noScreen = Mc.screen() == null;
        boolean l = pulse(0, left), r = pulse(1, right), f = pulse(2, forward), b = pulse(3, back);
        boolean rot = pulse(4, rotate);
        boolean u = pulse(7, up), dn = pulse(8, down);
        boolean lu = false, ld = false;
        while (layerUp.consumeClick()) lu = true;
        while (layerDown.consumeClick()) ld = true;
        boolean pl = false;
        while (place.consumeClick()) pl = true;
        boolean cp = false;
        while (copy.consumeClick()) cp = true;
        boolean openMenu = false;
        while (menu.consumeClick()) openMenu = true;
        boolean gh = hit(ghosts), li = hit(list), fi = hit(find), un = hit(undo), re = hit(redo), ft = hit(feet);
        if (!noScreen) return;
        if (openMenu) { BuildBlueprintClient.openMenuOrList(); return; }
        if (li) { Settings.hudShow = !Settings.hudShow; Settings.save(); Chat.bar(Settings.hudShow ? "Corner list shown" : "Corner list hidden  ·  " + KeyNames.list + " = show it"); }
        if (gh && BuildBlueprintClient.SESSION.loaded()) {
            var gs = BuildBlueprintClient.SESSION;
            gs.visible = !gs.visible;
            Chat.bar(gs.visible ? "Ghost blocks shown" : "Ghost blocks hidden  ·  " + KeyNames.ghosts + " = show them");
        }
        if (cp) { Copier.corner(); return; }
        Copier.tick();
        if (Copier.active) {   // copy mode: the arrow keys shape the selection box instead of moving the blueprint
            if (pl) { Copier.cancel(); return; }
            if (rot) { Copier.stretchTo(); return; }   // Page Down: reach the block you're looking at
            boolean modV = ctrl();
            String d = u ? "up" : dn ? "down" : l ? KeyLogic.direction(KeyLogic.Key.LEFT, modV) : r ? KeyLogic.direction(KeyLogic.Key.RIGHT, modV)
                    : f ? KeyLogic.direction(KeyLogic.Key.FORWARD, modV) : b ? KeyLogic.direction(KeyLogic.Key.BACK, modV) : null;
            if (d != null) Copier.nudge(d, shift() ? 5 : 1, alt(), PlayerInfo.yaw());
            return;
        }
        if (!BuildBlueprintClient.SESSION.loaded()) return;
        if (pl && Grab.active()) Grab.stop();
        if (pl) { BuildBlueprintClient.setLocked(!BuildBlueprintClient.SESSION.locked); return; }
        if (fi) { Finder.find(mc); return; }   // the nearest block still to place
        // Ctrl+Z / Ctrl+Y (or the keys set for them): undo / redo moving, turning and flipping the build
        boolean ctrlRaw = down(341) || down(345);   // left / right Ctrl
        boolean zNow = unset(undo.saveString()) && ctrlRaw && down(90), yNow = unset(redo.saveString()) && ctrlRaw && down(89), fNow = ctrlRaw && down(70);
        // Ctrl+F found the next block until 1.21, but Minecraft also swaps your hands on F: say which key it is now
        if (fNow && !fWas) Chat.bar("Find the next block is " + KeyNames.find + " now (change it in Controls)");
        fWas = fNow;
        boolean doUndo = un || (zNow && !zWas), doRedo = re || (yNow && !yWas);
        zWas = zNow; yWas = yNow;
        if ((doUndo || doRedo) && !BuildBlueprintClient.SESSION.locked) {
            boolean ok = doUndo ? BuildBlueprintClient.SESSION.undoPlace() : BuildBlueprintClient.SESSION.redoPlace();
            Chat.bar(ok ? (doUndo ? "Undid the last move / turn  ·  " + KeyNames.redo + " = redo" : "Redid it  ·  " + KeyNames.undo + " = undo") : (doUndo ? "Nothing to undo" : "Nothing to redo"));
            return;
        }
        if (ft) { Layers.toFeet(); return; }
        if (lu && shift()) Layers.jumpUnfinished();   // Shift+Home: the lowest layer with blocks missing
        else if (lu) Layers.step(1);
        if (ld) Layers.step(-1);
        if (Grab.active()) {   // carrying the build: push, pull, lift; the turn key turns it
            int n = shift() ? 5 : 1;
            boolean cv = ctrl();
            if (u || (f && cv)) Grab.nudge(0, n); else if (dn || (b && cv)) Grab.nudge(0, -n); else if (f) Grab.nudge(n, 0); else if (b) Grab.nudge(-n, 0);
            if (rot) s0().rotate(1);
            return;
        }
        boolean mod = ctrl();
        String dir = u ? "up" : dn ? "down" : l ? KeyLogic.direction(KeyLogic.Key.LEFT, mod) : r ? KeyLogic.direction(KeyLogic.Key.RIGHT, mod)
                : f ? KeyLogic.direction(KeyLogic.Key.FORWARD, mod) : b ? KeyLogic.direction(KeyLogic.Key.BACK, mod) : null;
        var s = BuildBlueprintClient.SESSION;
        if ((dir != null || rot) && s.locked) { Chat.bar("Blueprint is placed (locked). Unlock it in the Page Up menu to move it."); return; }
        int step = shift() ? 5 : 1;   // hold Shift to move 5 blocks at a time
        if (dir != null) { s.move(dir, step, PlayerInfo.yaw()); Chat.bar("Moved " + dir + (step > 1 ? " 5" : "") + "  ·  Shift = 5 blocks  ·  Delete = place it"); }
        if (rot) { s.rotate(1); Chat.bar("Rotated to " + s.turns() * 90 + " degrees"); }
    }
}
