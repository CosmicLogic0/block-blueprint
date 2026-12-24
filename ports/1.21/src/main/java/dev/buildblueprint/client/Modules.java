package dev.buildblueprint.client;

import java.lang.reflect.Method;

/**
 * Optional parts (the menu screen, the 3D preview and the keybinds) live in src/menu, src/preview and src/keys and are only
 * compiled when enableMenu / enablePreview / enableKeys are true in gradle.properties. They are found by name at
 * runtime, so the core mod builds and works without them.
 */
final class Modules {
    private Modules() {}

    private static Method call(String cls, String method) {
        try { return Class.forName(cls).getMethod(method); } catch (ReflectiveOperationException | LinkageError e) { return null; }
    }

    /** True when the keybind module was compiled in and started. */
    static boolean keysActive = false;

    /** The "materials menu" key (set by the keybind module), so the menu can close with the same key. */
    static net.minecraft.client.KeyMapping menuKey;

    private static boolean run(String cls) {
        Method m = call("dev.buildblueprint.client." + cls, "init");
        if (m == null) return false;
        try { m.invoke(null); return true; } catch (ReflectiveOperationException | LinkageError e) { return false; }
    }

    static void init() {
        Settings.load();
        CreatorServer.firstStart();
        Materials.init();
        AutoBuild.init();
        Grab.init();        // carry the build where you look
        GhostPick.init();
        Details.init();   // sign text, chest contents and banner patterns from schematics
        SignFill.init();   // writes the text of signs you place
        LastBlocks.init();   // sparkles over the last few blocks of a build
        AutoSwap.init();
        HeadsUp.init();     // running low on the block in your hand
        Chests.init();
        ChestTake.init();   // the Take button inside chests
        SessionStore.init();
        UpdateCheck.init();
        Welcome.init();
        run("PreviewModule");
        run("HudModule");
        run("ChestHighlight");   // green frames on the slots you need, inside chests
        keysActive = run("KeysModule");
        run("SyncClient");   // builds on the server: invite / join in game (when the server has the server part)
        run("UiTest");   // screenshot tour, only in the automatic launch test
    }

    /** Opens the materials screen. Returns false when the screen module isn't compiled in. */
    static boolean openMenu() {
        Method m = call("dev.buildblueprint.client.MenuModule", "open");
        if (m == null) return false;
        try { m.invoke(null); Welcome.opened(); return true; } catch (ReflectiveOperationException | LinkageError e) { return false; }
    }
}
