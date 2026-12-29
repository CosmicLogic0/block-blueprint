package dev.buildblueprint.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Screenshot tour for the automatic launch tests only. Does nothing in normal play (the property is never set).
 * <ul>
 *   <li>{@code -Dbuildblueprint.uitest=1}: waits for the first menu, then opens each Build Blueprint screen.</li>
 *   <li>{@code -Dbuildblueprint.uitest=world}: waits for the title screen, joins the test's local server
 *       ({@code -Dbuildblueprint.uitest.server=host:port}) once the game has finished loading, waits until the player is in the world,
 *       loads a build in front of the player, places it (ghost blocks + corner list), opens every screen and starts a
 *       copy box - so the parts that only run in a world (drawing ghosts, the corner list, copy mode) are tested too.</li>
 * </ul>
 * Before each picture it prints "BBUITEST shot &lt;name&gt;"; the test script takes the screenshot.
 */
public final class UiTest {
    private UiTest() {}

    private static int tick = 0, step = -1;
    private static boolean world, joined;
    private static String[] steps;
    private static final String[] MENU = {"settings", "settings-more", "saved", "build", "done"};
    /** The listing picture: a build seen from a little way off, placed, then built layer by layer (auto-build, needs op). */
    private static final String[] SHOWCASE = {"sc-ghost", "sc-menu", "sc-placed", "sc-layer-a", "sc-layer-b", "sc-layer-c", "sc-layer-d", "sc-layer-e",
            "sc-layer-f", "sc-layer-g", "sc-layer-h", "sc-layer-i", "sc-layer-j", "sc-layer-k", "sc-done", "done"};
    private static boolean showcase;
    private static final String[] WORLD = {"world-ghost", "world-placed", "world-held", "world-held-check", "world-sync", "world-sync-check", "world-sync-demo", "world-challenge-demo", "world-coop-demo", "world-only", "tour", "help-keys", "picture", "picture-check", "map-art", "map-check", "build-hidden", "build", "swap", "swap-search", "remove", "shopping", "q-here", "q-back", "q-upto", "q-slice", "q-hud", "q-hudmove", "q-need", "q-trip", "q-grab", "q-move", "q-end", "r-style", "s-space", "s-boxes", "t-edit", "u-copy", "u-fit", "v-diary", "v-done", "w-search", "w-help", "w-setup", "w-blue", "x-list", "x-edit", "x-style", "x-diary", "x-space", "x-setup", "x-lang", "x-end", "build-missing", "help", "inventory", "settings-extras", "build-raw", "world-extras", "world-coop", "done-card", "replay", "templates", "lang-es", "lang-ru", "lang-zh", "settings", "settings-more", "settings-colors", "help-server", "saved", "world-perf", "world-near", "world-special", "world-copy", "done"};

    public static void init() {
        String p = System.getProperty("buildblueprint.uitest");
        if (p == null) return;
        showcase = p.equals("showcase");
        world = p.equals("world") || showcase;
        steps = showcase ? SHOWCASE : world ? WORLD : MENU;
        ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("ui test", UiTest::tick));
    }

    private static void tick() {
        if (step < 0) {
            if (world) {   // join the server from the title screen, wait until we're in the world, then let the chunks load
                if (!PlayerInfo.inWorld()) {
                    if (joined) return;
                    if (Mc.screen() == null) { tick = 0; return; }
                    if (++tick == 1) System.out.println("BBUITEST waiting on " + Mc.screen().getClass().getSimpleName());
                    if (tick >= 200) { joined = true; tick = 0; connect(System.getProperty("buildblueprint.uitest.server", "127.0.0.1:25565")); }
                    return;
                }
                if (Mc.screen() != null) Mc.setScreen(null);
                if (++tick == 1) System.out.println("BBUITEST in world");
                if (tick < 300) return;
            } else {       // wait until the game has shown its first menu (title screen, or the first-launch welcome) for a while
                var sc = Mc.screen();
                if (sc == null) { tick = 0; return; }
                if (++tick == 1) System.out.println("BBUITEST waiting on " + sc.getClass().getSimpleName());
                if (tick < 200) return;
            }
            Settings.tourDone = true;   // the tour only where a step asks for it
            step = 0; tick = 0; open(steps[0]);
            return;
        }
        if (step >= steps.length) return;   // all steps done
        if ("world-perf".equals(steps[step])) perfTick();
        if ("world-near".equals(steps[step]) && tick == 100) System.out.println("BBUITEST perf nearby layers only: " + Perf.report());
        if (++tick == 40) pressF2();                                              // Minecraft's own screenshot, once the screen has settled
        if (tick == 70) System.out.println("BBUITEST shot " + steps[step]);     // the test picks up the newest screenshot now
        if (tick < 110) return;
        tick = 0;
        if (++step >= steps.length) return;
        open(steps[step]);
    }

    /** The big build: moved one block every other tick for a while (like holding an arrow key), then left still. */
    private static void perfTick() {
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return;
        if (tick == 2) { System.out.println("BBUITEST perf first frames: " + Perf.report()); Perf.reset(); }
        if (tick > 2 && tick <= 32 && tick % 2 == 0) s.ox += 1;
        if (tick == 34) { System.out.println("BBUITEST perf moving: " + Perf.report()); Perf.reset(); }
        if (tick == 100) {
            System.out.println("BBUITEST perf still: " + Perf.report());
            long t = System.nanoTime();
            for (int i = 0; i < 3; i++) Materials.refresh();
            System.out.println("BBUITEST perf block list: " + (System.nanoTime() - t) / 3000000 + " ms each time");
        }
    }

    /** Presses F2 through Minecraft's keyboard handler. Only works in the developer setup (names are scrambled in the real game). */
    private static void pressF2() {
        try {
            Object mc = net.minecraft.client.Minecraft.getInstance();
            Object kb = mc.getClass().getField("keyboardHandler").get(mc);
            Object win = mc.getClass().getMethod("getWindow").invoke(mc);
            long handle = 0;
            for (String n : new String[]{"getWindow", "handle"}) {
                try { handle = (Long) win.getClass().getMethod(n).invoke(win); break; } catch (ReflectiveOperationException ignored) {}
            }
            for (java.lang.reflect.Method m : kb.getClass().getDeclaredMethods()) {
                if (!m.getName().equals("keyPress")) continue;
                m.setAccessible(true);
                Class<?>[] p = m.getParameterTypes();
                if (p.length == 5) { m.invoke(kb, handle, 291, 0, 1, 0); m.invoke(kb, handle, 291, 0, 0, 0); return; }   // (window, key, scancode, action, mods)
                if (p.length == 3) {                                                                                     // (window, action, KeyEvent) on newer versions
                    Object ev = p[2].getConstructor(int.class, int.class, int.class).newInstance(291, 0, 0);
                    m.invoke(kb, handle, 1, ev); m.invoke(kb, handle, 0, ev); return;
                }
            }
        } catch (Throwable ignored) {}   // the test script takes the picture itself instead
    }


    /**
     * Joins a server like the Multiplayer screen does. Found by parameter types, not names, so the same code works on
     * every version (1.16 opens the connect screen directly; 1.17+ has a static method that takes the address).
     */
    private static void connect(String address) {
        String host = address.contains(":") ? address.substring(0, address.indexOf(':')) : address;
        int port = address.contains(":") ? Integer.parseInt(address.substring(address.indexOf(':') + 1)) : 25565;
        System.out.println("BBUITEST joining " + host + ":" + port);
        try {
            Object mc = net.minecraft.client.Minecraft.getInstance();
            Object parent = Mc.screen();
            Class<?> cs = net.minecraft.client.gui.screens.ConnectScreen.class;
            Class<?> scr = net.minecraft.client.gui.screens.Screen.class, mcc = net.minecraft.client.Minecraft.class;
            Class<?> sd = net.minecraft.client.multiplayer.ServerData.class;
            for (java.lang.reflect.Method m : cs.getDeclaredMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (!java.lang.reflect.Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class || p.length < 4 || p[0] != scr || p[1] != mcc) continue;
                Object[] a = new Object[p.length];
                a[0] = parent; a[1] = mc;
                for (int i = 2; i < p.length; i++) {
                    if (p[i] == sd) a[i] = serverData(sd, host + ":" + port);
                    else if (p[i] == boolean.class) a[i] = false;
                    else {
                        try { a[i] = p[i].getConstructor(String.class, int.class).newInstance(host, port); } catch (NoSuchMethodException e) {
                            a[i] = null;   // 26.4: ServerAddress is made by a static method that reads "host:port"
                            for (java.lang.reflect.Method f : p[i].getDeclaredMethods())
                                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) && f.getReturnType() == p[i] && f.getParameterCount() == 1 && f.getParameterTypes()[0] == String.class) {
                                    f.setAccessible(true); a[i] = f.invoke(null, host + ":" + port); break;
                                }
                        }
                    }
                }
                m.setAccessible(true);
                m.invoke(null, a);
                return;
            }
            for (java.lang.reflect.Constructor<?> c : cs.getDeclaredConstructors()) {   // 1.16: new ConnectScreen(parent, minecraft, host, port)
                Class<?>[] p = c.getParameterTypes();
                if (p.length == 4 && p[0] == scr && p[1] == mcc && p[2] == String.class && p[3] == int.class) {
                    c.setAccessible(true);
                    Mc.setScreen((net.minecraft.client.gui.screens.Screen) c.newInstance(parent, mc, host, port));
                    return;
                }
            }
            System.out.println("BBUITEST connect failed: no way to join found");
        } catch (Throwable t) {
            Throwable c = t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null ? t.getCause() : t;
            System.out.println("BBUITEST connect failed: " + c);
            c.printStackTrace(System.out);
        }
    }

    private static Object serverData(Class<?> sd, String ip) throws ReflectiveOperationException {
        for (java.lang.reflect.Constructor<?> c : sd.getConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length != 3 || p[0] != String.class || p[1] != String.class) continue;
            if (p[2] == boolean.class) return c.newInstance("Test", ip, false);
            if (p[2].isEnum()) { Object[] k = p[2].getEnumConstants(); return c.newInstance("Test", ip, k[k.length - 1]); }   // Type.OTHER
        }
        throw new NoSuchMethodException("ServerData constructor");
    }

    private static void loadTestBuild() {
        try {
            var list = SavedBuilds.list();
            if (list.isEmpty()) { System.out.println("BBUITEST no saved builds to load"); return; }
            var bp = SavedBuilds.blueprint(list.get(0));
            if (PlayerInfo.inWorld()) BuildBlueprintClient.SESSION.load(bp, PlayerInfo.x(), PlayerInfo.y(), PlayerInfo.z(), PlayerInfo.yaw());
            else BuildBlueprintClient.SESSION.load(bp, 0, 64, 0, 0f);
            System.out.println("BBUITEST loaded " + bp.blockCount() + " blocks");
            try {   // direction check: a stair placed upside down and facing south, against one that should face north
                String probe = "minecraft:oak_stairs[facing=south,half=top]";
                String seen = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, probe, false).blockState().toString();
                System.out.println("BBUITEST direction check: " + seen + " -> right way " + dev.buildblueprint.core.Orient.ok("minecraft:oak_stairs[facing=north,half=bottom]", seen)
                        + " (" + dev.buildblueprint.core.Orient.fix("minecraft:oak_stairs[facing=north,half=bottom]", seen) + "), same way " + dev.buildblueprint.core.Orient.ok(probe, seen));
            } catch (Exception e) { System.out.println("BBUITEST direction check failed: " + e); }
            System.out.println("BBUITEST renamed blocks: chain -> " + Swapper.fixState("minecraft:chain[axis=y]") + ", iron_chain -> " + Swapper.fixState("minecraft:iron_chain[axis=y]") + ", grass -> " + Swapper.fixState("minecraft:grass"));
        } catch (Exception e) { System.out.println("BBUITEST load failed: " + e); }
    }

    /** Sets the language the mod's texts use (only ours: the game's own texts stay as they were). */
    private static void lang(String code) {
        try { net.minecraft.client.Minecraft.getInstance().options.languageCode = code; } catch (Throwable t) { System.out.println("BBUITEST language failed: " + t); }
    }

    /** Blank world test: puts a stone (on this side only) in the first spot of the build that should be empty, so the setting has something to find. */
    private static net.minecraft.core.BlockPos strayBlock() {
        try {
            var s = BuildBlueprintClient.SESSION;
            if (!s.loaded()) return null;
            dev.buildblueprint.core.Blueprint bp = s.blueprint();
            for (int i = 0; i < bp.cells.length; i++) if (bp.cells[i] == 0) {
                int x = i % bp.sx, z = (i / bp.sx) % bp.sz, y = i / (bp.sx * bp.sz);
                net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(s.ox + x, s.oy + y, s.oz + z);
                net.minecraft.client.Minecraft.getInstance().level.setBlock(p, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                return p;
            }
        } catch (Throwable t) { System.out.println("BBUITEST stray block failed: " + t); }
        return null;
    }

    /** Showcase only (runs on 26.x, where names are readable): a chat command, and flying so the camera stays put. By name, so it compiles everywhere. */
    private static void cmd(String c) {
        try {
            Object pl = net.minecraft.client.Minecraft.getInstance().player;
            Object conn = pl.getClass().getField("connection").get(pl);
            conn.getClass().getMethod("sendCommand", String.class).invoke(conn, c);
        } catch (Throwable t) { System.out.println("BBUITEST command failed: " + t); }
    }
    private static void fly() {
        try {
            Object pl = net.minecraft.client.Minecraft.getInstance().player;
            if (pl == null) return;
            Object ab = pl.getClass().getMethod("getAbilities").invoke(pl);
            ab.getClass().getField("flying").setBoolean(ab, true);
            pl.getClass().getMethod("onUpdateAbilities").invoke(pl);
        } catch (Throwable t) { System.out.println("BBUITEST fly failed: " + t); }
    }

    /** Puts the player a little way off the build, up in the air, looking at it (flying, so they stay there). */
    private static String camera;   // the same spot every time
    private static void viewBuild() {
        var s = BuildBlueprintClient.SESSION;
        var bp = s.blueprint();
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (bp == null || mc.player == null) return;
        if (camera != null) { cmd(camera); fly(); return; }
        double cx = s.ox + bp.sx / 2.0, cy = s.oy + bp.sy * 0.4, cz = s.oz + bp.sz / 2.0;
        double dx = PlayerInfo.x() - cx, dz = PlayerInfo.z() - cz;
        double ang = Math.atan2(dz, dx) + 0.6;                       // a bit to the side, so you see two walls
        double dist = Math.max(bp.sx, bp.sz) * 0.8 + 4, ex = cx + Math.cos(ang) * dist, ez = cz + Math.sin(ang) * dist, ey = s.oy + bp.sy * 0.75 + 3;
        double tx = cx - ex, ty = cy - (ey + 1.62), tz = cz - ez;
        float yaw = (float) Math.toDegrees(Math.atan2(-tx, tz)), pitch = (float) -Math.toDegrees(Math.atan2(ty, Math.sqrt(tx * tx + tz * tz)));
        cmd("time set noon"); cmd("weather clear");
        camera = String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", ex, ey, ez, yaw, pitch);
        cmd(camera);
        fly();
        System.out.println("BBUITEST view from " + (int) ex + " " + (int) ey + " " + (int) ez);
    }

    private static String grabAt = "";
    private static void open(String what) {
        if (!what.startsWith("lang-")) lang("en_us");
        switch (what) {
            case "sc-ghost" -> { Mc.setScreen(null); Settings.hudScale = 75; loadTestBuild(); viewBuild(); }
            case "sc-menu" -> Mc.setScreen(new MaterialsScreen(true));
            case "sc-placed" -> { Mc.setScreen(null); BuildBlueprintClient.setLocked(true); viewBuild(); }
            case "sc-layer-a", "sc-layer-b", "sc-layer-c", "sc-layer-d", "sc-layer-e", "sc-layer-f", "sc-layer-g", "sc-layer-h", "sc-layer-i", "sc-layer-j", "sc-layer-k" -> {
                Mc.setScreen(null);
                fly();
                if (Materials.placed() < Materials.totalBlocks() && !AutoBuild.running()) AutoBuild.start(BuildBlueprintClient.SESSION.layer);
                System.out.println("BBUITEST showcase layer " + (BuildBlueprintClient.SESSION.layer + 1) + ", placed " + Materials.placed() + "/" + Materials.totalBlocks());
            }
            case "sc-done" -> { Mc.setScreen(null); if (Stats.completeAt > 0) Stats.completeAt = System.currentTimeMillis(); System.out.println("BBUITEST showcase done, placed " + Materials.placed() + "/" + Materials.totalBlocks()); }
            case "lang-es" -> {   // the mod's texts in other languages (Latin, Cyrillic and Chinese letters)
                lang("es_es"); Mc.setScreen(new MaterialsScreen(true));
                System.out.println("BBUITEST tr es: " + Tr.t("Layer 3 of 10") + " | " + Tr.t("Turned to 90 degrees") + " | " + Tr.t("Build complete! 120 blocks · 4m 10s building time · 30 blocks a minute."));
            }
            case "lang-ru" -> { lang("ru_ru"); Mc.setScreen(new HelpScreen(null, 7)); System.out.println("BBUITEST tr ru: " + Tr.t("Layer 3 of 10")); }
            case "lang-zh" -> { lang("zh_cn"); SettingsScreen.more = false; SettingsScreen.extras = true; Mc.setScreen(new SettingsScreen(null)); System.out.println("BBUITEST tr zh: " + Tr.t("Layer 3 of 10")); }
            case "world-ghost" -> { Mc.setScreen(null); loadTestBuild(); }
            case "world-placed" -> { Mc.setScreen(null); BuildBlueprintClient.setLocked(true); System.out.println("BBUITEST placed, layer " + (BuildBlueprintClient.SESSION.layer + 1)); }
            case "world-special" -> {   // blocks the game draws in a special way: their ghosts use look-alike blocks
                Mc.setScreen(null); Settings.nearLayers = false;
                String[] pal = {"minecraft:oak_sign[rotation=8,waterlogged=false]", "minecraft:red_bed[facing=north,occupied=false,part=foot]",
                        "minecraft:skeleton_skull[rotation=8]", "minecraft:trapped_chest[facing=north,type=single,waterlogged=false]",
                        "minecraft:chest[facing=north,type=single,waterlogged=false]", "minecraft:ender_chest[facing=north,waterlogged=false]",
                        "minecraft:white_banner[rotation=8]", "minecraft:shulker_box[facing=up]"};   // the chests in the middle, in view
                int[] cells = new int[pal.length * 2];
                for (int i = 0; i < pal.length; i++) cells[i * 2] = i + 1;
                BuildBlueprintClient.setLocked(false);
                BuildBlueprintClient.SESSION.load(new dev.buildblueprint.core.Blueprint("Special blocks", pal.length * 2, 1, 1, pal, cells), PlayerInfo.x(), PlayerInfo.y(), PlayerInfo.z(), PlayerInfo.yaw());
                StringBuilder sb = new StringBuilder();
                for (String st : pal) sb.append(dev.buildblueprint.core.MaterialMap.blockId(st)).append(" -> ").append(String.join("/", dev.buildblueprint.core.Standin.of(dev.buildblueprint.core.MaterialMap.blockId(st)))).append("; ");
                System.out.println("BBUITEST stand-ins: " + sb);
            }
            case "world-perf" -> {   // a big build (240,000 blocks): how long the ghost preview and the block list take
                Mc.setScreen(null);
                String[] pal = {"minecraft:stone_bricks", "minecraft:oak_planks", "minecraft:glass", "minecraft:grass_block[snowy=false]",
                        "minecraft:oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]", "minecraft:oak_leaves[distance=7,persistent=true]"};
                int sx = 100, sy = 40, sz = 100, n = 0;
                int[] cells = new int[sx * sy * sz];
                for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++)
                    if ((x * 7 + y * 13 + z * 3) % 5 < 3) { cells[(y * sz + z) * sx + x] = 1 + (x + y + z) % pal.length; n++; }
                BuildBlueprintClient.SESSION.load(new dev.buildblueprint.core.Blueprint("Perf test", sx, sy, sz, pal, cells), PlayerInfo.x(), PlayerInfo.y(), PlayerInfo.z(), PlayerInfo.yaw());
                Perf.reset();
                System.out.println("BBUITEST perf loaded " + n + " blocks");
            }
            case "world-near" -> {   // the same big build with "nearby layers only" on
                Mc.setScreen(null); Settings.nearLayers = true; Perf.reset();
            }
            case "shopping" -> {
                Mc.setScreen(new ShoppingScreen(null, false));
                System.out.println("BBUITEST gather run: " + ShoppingScreen.carry(40) + " | " + ShoppingScreen.carry(12) + " | " + ShoppingScreen.stacks(40, 16) + " | " + ShoppingScreen.stacks(130, 64));
                System.out.println("BBUITEST bug report: " + BugReport.text().replace("\n", " | "));
                StringBuilder kb = new StringBuilder();
                for (net.minecraft.client.KeyMapping k : net.minecraft.client.Minecraft.getInstance().options.keyMappings)
                    if (k.getName().startsWith("key.buildblueprint")) kb.append(k.getName().substring(19)).append('=').append(k.saveString().replace("key.keyboard.", "")).append(' ');
                System.out.println("BBUITEST keybinds: " + kb + "| hints: up " + KeyNames.up + ", down " + KeyNames.down + ", fast " + KeyNames.fast + ", shrink " + KeyNames.shrink + ", rotate " + KeyNames.rotate);
            }
            // 1.21 - 1.30: several builds per world, layer views, the movable list, blocks before loading, trips, carrying the build
            case "q-here" -> {
                Mc.setScreen(null);
                if (!BuildBlueprintClient.SESSION.locked) BuildBlueprintClient.setLocked(true);
                String first = BuildBlueprintClient.SESSION.blueprint().name; int x0 = BuildBlueprintClient.SESSION.ox;
                boolean ok = SessionStore.makeRoom();
                String after = "aside " + ok + ", loaded " + BuildBlueprintClient.SESSION.loaded() + ", others " + SessionStore.others().size();
                String[] pal = {"minecraft:oak_planks", "minecraft:glass"}; int[] cells = new int[5 * 4 * 5];
                for (int i = 0; i < cells.length; i++) cells[i] = i % 7 == 0 ? 2 : 1;
                BuildBlueprintClient.SESSION.load(new dev.buildblueprint.core.Blueprint("Second build", 5, 4, 5, pal, cells), PlayerInfo.x() + 12, PlayerInfo.y(), PlayerInfo.z(), PlayerInfo.yaw());
                BuildBlueprintClient.setLocked(true);
                System.out.println("BBUITEST builds here: " + after + " (" + first + " at " + x0 + ")");
                Mc.setScreen(new WorldBuildsScreen(null));
            }
            case "q-back" -> {
                java.util.List<SessionStore.Slot> o = SessionStore.others();
                boolean sw = !o.isEmpty() && SessionStore.switchTo(o.get(0));
                var s = BuildBlueprintClient.SESSION;
                System.out.println("BBUITEST switched back: " + sw + " to " + (s.loaded() ? s.blueprint().name + " at " + s.ox + " placed " + s.locked : "nothing") + ", others " + SessionStore.others().size());
                for (SessionStore.Slot b : SessionStore.others()) SessionStore.forget(b);
                System.out.println("BBUITEST after remove: others " + SessionStore.others().size());
                Mc.setScreen(new MaterialsScreen(true));
            }
            case "q-upto" -> { Mc.setScreen(null); BuildBlueprintClient.SESSION.layer = 1; Layers.nextView(); System.out.println("BBUITEST view: " + Layers.viewLabel() + " = " + BuildBlueprintClient.SESSION.viewName(Materials.layer()) + ", " + Materials.layerRows().size() + " kinds"); }
            case "q-slice" -> { Layers.nextView(); Layers.nextView(); Layers.step(1); System.out.println("BBUITEST view: " + Layers.viewLabel() + " = " + BuildBlueprintClient.SESSION.viewName(Materials.layer()) + ", " + Materials.layerRows().size() + " kinds"); }
            case "q-hud" -> { Layers.nextView(); Layers.nextView(); Settings.hudX = 500; Settings.hudY = 400; Settings.hudCompact = true; Settings.hudScale = 100; }
            case "q-hudmove" -> Mc.setScreen(new HudMoveScreen(null));
            case "q-need" -> Mc.setScreen(new NeedScreen(null, "Test build", BuildBlueprintClient.SESSION.blueprint()));
            case "q-trip" -> { Settings.hudX = -1; Settings.hudCompact = false; Settings.hudScale = 50; System.out.println("BBUITEST trip: " + Trip.line() + " | " + Trip.name(5) + " | " + Trip.rows(5).size() + " kinds"); Mc.setScreen(new ShoppingScreen(null, true)); }
            case "q-grab" -> { Mc.setScreen(null); BuildBlueprintClient.setLocked(false); grabAt = BuildBlueprintClient.SESSION.ox + "," + BuildBlueprintClient.SESSION.oy + "," + BuildBlueprintClient.SESSION.oz; Grab.start(); Grab.nudge(6, 2); }
            case "q-move" -> {
                var s = BuildBlueprintClient.SESSION;
                String now = s.ox + "," + s.oy + "," + s.oz;
                boolean on = Grab.active(); Grab.stop();
                boolean undone = s.undoPlace();
                System.out.println("BBUITEST grab: active " + on + ", from " + grabAt + " to " + now + ", one undo back: " + (undone && grabAt.equals(s.ox + "," + s.oy + "," + s.oz)));
                Mc.setScreen(new MoveScreen(null));
            }
            case "q-end" -> { Mc.setScreen(null); BuildBlueprintClient.setLocked(true); }
            case "r-style" -> {   // 1.31: a whole wood (or stone, or color) at once, then back
                BuildBlueprintClient.setLocked(false); Materials.refresh();
                StyleScreen st = new StyleScreen(null); Mc.setScreen(st);
                String before = String.join("|", BuildBlueprintClient.SESSION.blueprint().palette), done = st.testChange();
                boolean undone = BuildBlueprintClient.SESSION.undoSwap() && before.equals(String.join("|", BuildBlueprintClient.SESSION.blueprint().palette));
                System.out.println("BBUITEST style: " + done + ", undo " + undone);
                StyleScreen s2 = new StyleScreen(null); Mc.setScreen(s2); s2.testPick(0);
            }
            case "s-space" -> {   // 1.32: sunk 2 blocks into the ground, so there's something to dig
                var s = BuildBlueprintClient.SESSION;
                s.mark(); s.put(s.ox, s.oy - 2, s.oz); Materials.refresh();
                SpaceCheck.Result r = SpaceCheck.check();
                System.out.println("BBUITEST space: " + (r == null ? "nothing" : r.digTotal + " to dig " + r.dig + ", " + r.gaps + "/" + r.bottom + " hang") + ", best height " + SpaceCheck.bestHeight() + ", warning " + SpaceCheck.warning());
                Mc.setScreen(new SpaceScreen(null));
            }
            case "s-boxes" -> { Mc.setScreen(null); SpaceCheck.showing = false; SpaceCheck.toggle(); System.out.println("BBUITEST space boxes: " + EntitySpots.left().size()); BuildBlueprintClient.SESSION.layer = 0; }
            case "t-edit" -> {   // 1.33: repeat a layer, cut a part, undo both
                if (SpaceCheck.showing) SpaceCheck.toggle();
                BuildBlueprintClient.SESSION.undoPlace(); Materials.refresh();
                EditScreen es = new EditScreen(null); Mc.setScreen(es);
                System.out.println("BBUITEST edit: " + es.testEdit());
            }
            case "u-copy" -> {   // 1.34: a little hut in the world: fit the box to it, copy it, save it, read it back
                Mc.setScreen(null);
                var mc = net.minecraft.client.Minecraft.getInstance();
                net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos((int) Math.floor(mc.player.getX()) + 40, (int) Math.floor(mc.player.getY()) + 20, (int) Math.floor(mc.player.getZ()));
                var wood = net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState();
                java.util.List<net.minecraft.core.BlockPos> put = new java.util.ArrayList<>();
                for (int y = 0; y < 3; y++) for (int z = 0; z < 4; z++) for (int x = 0; x < 5; x++) if (y == 0 || x == 0 || x == 4 || z == 0 || z == 3) { var b = at.offset(x, y, z); mc.level.setBlock(b, wood, 3); put.add(b); }
                Copier.start(); Copier.c1 = Copier.c2 = at;
                boolean fit = Copier.fit(); int[] sz = Copier.size();
                var bp = Copier.capture("x");
                String kept = "no";
                if (bp != null) try {   // sign text and an item frame have to survive saving and loading
                    var full = new dev.buildblueprint.core.Blueprint("BB test copy", bp.sx, bp.sy, bp.sz, bp.palette, bp.cells,
                            java.util.Collections.singletonList(new dev.buildblueprint.core.Blueprint.Ent("minecraft:item_frame", 1.5, 1.5, 0.97, 0f, "minecraft:clock")),
                            java.util.Collections.singletonList(new dev.buildblueprint.core.Blueprint.Detail(1, 1, 1, dev.buildblueprint.core.Blueprint.Detail.SIGN, new String[]{"Hello", "", "", ""})));
                    SavedBuilds.Entry en = SavedBuilds.save("BB test copy", full);
                    SavedBuilds.rename(en, "BB test copy 2");
                    for (SavedBuilds.Entry q : SavedBuilds.list()) if (q.file().equals(en.file())) { var back = SavedBuilds.blueprint(q); kept = q.name() + " " + back.blockCount() + " blocks, " + Copier.extrasLine(back) + ", " + back.entities.get(0).item + ", " + back.details.get(0).lines[0]; }
                    SavedBuilds.delete(en);
                } catch (Exception e) { kept = "failed " + e; }
                System.out.println("BBUITEST copy: fit " + fit + " " + Copier.fitted + " blocks, box " + sz[0] + "x" + sz[1] + "x" + sz[2] + " (5x3x4), saved and read back: " + kept);
                MenuModule.openCopy();
                for (var b : put) mc.level.setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            case "u-fit" -> { Copier.cancel(); Mc.setScreen(null); }
            case "v-diary" -> {   // 1.35: a made-up month
                var di = new dev.buildblueprint.core.Diary(); long now = BuildDiary.today();
                String[] kinds = {"minecraft:oak_planks", "minecraft:stone_bricks", "minecraft:glass", "minecraft:spruce_stairs", "minecraft:oak_log", "minecraft:white_wool"};
                for (int i = 0; i < 40; i++) { int n = i == 9 || i > 33 ? 0 : 60 + (i * 7919 % 13) * 45; if (n > 0) { di.placed(now - i, kinds[i % 6], n); di.time(now - i, n * 4000L); } }
                di.finished(now - 12, "Oak Windmill", 1834, 5_400_000L); di.finished(now - 3, "Harbor Tugboat", 962, 2_700_000L);
                System.out.println("BBUITEST diary: real " + BuildDiary.get().blocks() + " blocks, demo " + di.blocks() + ", streak " + di.streak(now) + ", next " + di.nextGoal());
                BuildDiary.demo(di); Settings.dayGoal = 250;
                Mc.setScreen(new DiaryScreen(null));
            }
            case "v-done" -> { DiaryScreen ds = new DiaryScreen(null); DiaryScreen.testDone(true); Mc.setScreen(ds); }
            case "w-search" -> { SettingsScreen.more = SettingsScreen.extras = SettingsScreen.colors = false; SettingsScreen.testSearch("block"); Mc.setScreen(new SettingsScreen(null)); }   // 1.36
            case "w-help" -> { SettingsScreen.testSearch(""); SettingsScreen.colors = true; Colors.help(1); UiKit.sync(); Mc.setScreen(new SettingsScreen(null)); System.out.println("BBUITEST color help: green " + Integer.toHexString(UiKit.GREEN) + ", red " + Integer.toHexString(UiKit.RED) + ", mistakes " + Integer.toHexString(Colors.red()) + ", in hand " + Integer.toHexString(Colors.hint(true))); }
            case "w-setup" -> { SettingsScreen.colors = false; Mc.setScreen(new SetupScreen(null)); }
            case "w-blue" -> {
                Settings.setup(0); String a = Settings.hudLines + " " + Settings.hudStats + " " + Settings.ghostHand; Settings.setup(1);
                System.out.println("BBUITEST setup: simple " + a + ", usual " + Settings.hudLines + " " + Settings.hudStats + " " + Settings.ghostHand);
                Mc.setScreen(new MaterialsScreen(true));
            }
            case "x-list" -> { Settings.lang = "de"; Mc.setScreen(new MaterialsScreen(true)); }   // 1.37: the new screens in other languages
            case "x-edit" -> { Settings.lang = "fr"; Mc.setScreen(new EditScreen(null)); }
            case "x-style" -> { Settings.lang = "ru"; Mc.setScreen(new StyleScreen(null)); }
            case "x-diary" -> { Settings.lang = "es"; Mc.setScreen(new DiaryScreen(null)); }
            case "x-space" -> { Settings.lang = "zh"; Mc.setScreen(new SpaceScreen(null)); }
            case "x-setup" -> { Settings.lang = "pt"; Mc.setScreen(new SetupScreen(null)); }
            case "x-lang" -> { Settings.lang = "de"; Mc.setScreen(new SettingsScreen(null)); System.out.println("BBUITEST lang: " + Tr.lang() + ", after it " + Tr.next("de") + ", last " + Tr.next("zh") + "| " + Tr.t("Layer 3 needs:") + " | " + Tr.t("Quick setup: Simple")); }
            case "x-end" -> { Settings.lang = ""; Mc.setScreen(null); }
            case "world-copy" -> {
                Colors.help(0); UiKit.sync();
                if (Settings.dayGoal == 250) { Settings.dayGoal = 0; DiaryScreen.testDone(false); BuildDiary.forgetDemo(); }
                if (SpaceCheck.showing) SpaceCheck.toggle();
                Mc.setScreen(null);
                BuildBlueprintClient.setLocked(false); BuildBlueprintClient.SESSION.clear();
                Copier.start();
                if (Copier.c1 != null) Copier.c2 = Copier.c1.offset(6, 4, 6);
            }
            case "world-held" -> {   // spots for held block: hold the next block's item
                Mc.setScreen(null);
                String st = Hint.state;
                dev.buildblueprint.core.MaterialMap.Req r = st == null ? null : dev.buildblueprint.core.MaterialMap.of(st);
                net.minecraft.world.item.ItemStack hold = r != null ? Materials.stackFor(r.itemId()) : net.minecraft.world.item.ItemStack.EMPTY;
                if (hold.isEmpty()) for (Materials.Row row : Materials.rows()) if (row.left() > 0 && !row.icon().isEmpty()) { hold = row.icon(); break; }   // no next block yet: any block still needed
                if (!hold.isEmpty()) net.minecraft.client.Minecraft.getInstance().player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, hold.copy());
                System.out.println("BBUITEST held: " + (hold.isEmpty() ? "nothing (no block still needed)" : hold.getHoverName().getString()));
            }
            case "world-held-check" -> {
                System.out.println("BBUITEST held spots: " + PreviewModule.spotCount() + ", next block box green: " + Hint.inHand);
                var pl = net.minecraft.client.Minecraft.getInstance().player;   // broken-block alert: a done block goes missing, then comes back
                long at = pl == null ? 0L : net.minecraft.core.BlockPos.asLong((int) Math.floor(pl.getX()) + 2, (int) Math.floor(pl.getY()), (int) Math.floor(pl.getZ()) + 2);
                Mistakes.broke(at, "minecraft:oak_planks", "minecraft:oak_planks"); Mistakes.sayBroken();
                int n1 = Mistakes.brokenCount(); boolean pointing = Mistakes.aim(net.minecraft.client.Minecraft.getInstance()); String hint = Hint.name;
                Mistakes.back(at);
                System.out.println("BBUITEST broken alert: " + n1 + " pointing " + pointing + " (" + hint + "), after putting back " + Mistakes.brokenCount());
                Hint.clear();
            }
            case "world-sync" -> {   // the server part (when the test server has it): invite yourself, the invite comes back
                String me = net.minecraft.client.Minecraft.getInstance().player.getName().getString();
                System.out.println("BBUITEST sync: available=" + SyncClient.available() + " kind=" + SyncClient.serverKind() + " invite: " + (SyncClient.available() ? SyncClient.invite(me) : "-"));
                SyncClient.askGallery();
            }
            case "world-sync-check" -> {
                System.out.println("BBUITEST sync check: invites " + SyncClient.invites().size());
                System.out.println("BBUITEST gallery list: " + SyncClient.gallery().size() + " files");
                if (!SyncClient.gallery().isEmpty()) SyncClient.getFromGallery(SyncClient.gallery().get(0)[0]);   // the test server has one build in its gallery
                if (!SyncClient.gallery().isEmpty()) SyncClient.like(SyncClient.gallery().get(0)[0]);             // 1.12.0 servers: likes and the weekly challenge
                SyncClient.askChallenge();
                if (SyncClient.available()) Mc.setScreen(new ServerScreen(null));
            }
            case "world-sync-demo" -> {   // pictures: a busy server (first: did the real server answer the like and the challenge?)
                String f = SyncClient.gallery().isEmpty() ? "" : SyncClient.gallery().get(0)[0];
                System.out.println("BBUITEST social: version2 " + SyncClient.social() + ", likes " + SyncClient.likes(f) + " liked " + SyncClient.liked(f) + ", challenge " + (SyncClient.challengeFile().isEmpty() ? "none" : SyncClient.challengeFile()) + " " + SyncClient.challengeWeek());
                SyncClient.demo(true); Mc.setScreen(new ServerScreen(null));
            }
            case "world-challenge-demo" -> Mc.setScreen(new ChallengeScreen(null));
            case "world-coop-demo" -> {
                System.out.println("BBUITEST gallery got: " + (SyncClient.lastSaved.isEmpty() ? "nothing" : SyncClient.lastSaved));
                Mc.setScreen(new CoopScreen(null));
            }
            case "world-only" -> {   // the eye: shift-click shows only one block's ghosts
                SyncClient.demo(false);
                net.minecraft.client.Minecraft.getInstance().player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                Mc.setScreen(null);
                Materials.refresh();
                var rows = Materials.rows();
                if (rows.isEmpty()) { System.out.println("BBUITEST nothing to hide"); return; }
                java.util.List<String> all = new java.util.ArrayList<>();
                for (Materials.Row r : rows) all.add(r.id());
                Hide.only(rows.get(0).id(), all);
                System.out.println("BBUITEST showing only " + rows.get(0).id() + ", " + Hide.count() + " hidden");
            }
            case "build-hidden" -> Mc.setScreen(new MaterialsScreen(false));   // the list with the closed eyes
            case "settings" -> { SettingsScreen.more = false; SettingsScreen.extras = false; SettingsScreen.colors = false; Mc.setScreen(new SettingsScreen(null)); }
            case "settings-more" -> { SettingsScreen.more = true; SettingsScreen.extras = false; Mc.setScreen(new SettingsScreen(null)); }
            case "settings-colors" -> {   // the Colors page, with a purple ghost and orange mistake boxes picked
                Settings.ghostColor = 7; Settings.redColor = 1;
                System.out.println("BBUITEST colors: ghost " + Colors.name(Settings.ghostColor) + " " + Integer.toHexString(Colors.ghost(0xFFFFFF)) + ", red " + Integer.toHexString(Colors.red()) + ", hint " + Integer.toHexString(Colors.hint(false)) + "/" + Integer.toHexString(Colors.hint(true)) + ", chest " + Integer.toHexString(Colors.chest()));
                SettingsScreen.colors = true; Mc.setScreen(new SettingsScreen(null));
            }
            case "help-server" -> {   // the creator's server button: adds it once, never twice
                SettingsScreen.colors = false; Settings.ghostColor = -1; Settings.redColor = 0;
                boolean before = CreatorServer.added();   // true: the mod put it in the list on first start
                String m1 = CreatorServer.add(), m2 = CreatorServer.add();
                System.out.println("BBUITEST creator server: before " + before + ", add: " + m1 + " | again: " + m2 + " | in list " + CreatorServer.added());
                Mc.setScreen(new HelpScreen(null, 7));
            }
            case "saved" -> {
                Mc.setScreen(new SavedBuildsScreen());
                try {   // a big build (80 x 50 x 80, about 200,000 blocks): the picture must be quick to work out and small to draw
                    String[] pal = {"minecraft:stone", "minecraft:oak_planks", "minecraft:glass", "minecraft:red_wool", "minecraft:spruce_log[axis=y]"};
                    int sx = 80, sy = 50, sz = 80; int[] cells = new int[sx * sy * sz];
                    for (int i = 0; i < cells.length; i++) cells[i] = (i * 2654435761L % 7) < 4 ? (int) (i * 40503L % 5) + 1 : 0;
                    System.out.println("BBUITEST big picture: " + SavedBuildsScreen.bench(new dev.buildblueprint.core.Blueprint("Big", sx, sy, sz, pal, cells)));
                } catch (Throwable t) { System.out.println("BBUITEST big picture failed: " + t); }
            }
            case "build" -> {
                Hide.showAll();
                if (!BuildBlueprintClient.SESSION.loaded()) loadTestBuild();
                Mc.setScreen(new MaterialsScreen(true));
            }
            case "swap", "swap-search" -> {   // the swap screen for the most used block, then with a search typed
                Materials.refresh();
                var rows = Materials.rows();
                if (rows.isEmpty()) { System.out.println("BBUITEST no materials to swap"); return; }
                SwapScreen sw = new SwapScreen(new MaterialsScreen(), rows.get(0).id());
                Mc.setScreen(sw);
                System.out.println("BBUITEST swap options " + Swapper.allOptions().size() + " similar " + Swapper.similar(rows.get(0).id()).size());
                if (what.equals("swap-search")) sw.testSearch("stairs");
            }
            case "build-missing" -> {   // pretend the build has a block this version doesn't have (made in a newer version)
                var bp = BuildBlueprintClient.SESSION.blueprint();
                if (bp != null && bp.palette.length > 0) {
                    String victim = dev.buildblueprint.core.MaterialMap.blockId(bp.palette[bp.palette.length - 1]);
                    BuildBlueprintClient.SESSION.mapPalette(st -> dev.buildblueprint.core.MaterialMap.blockId(st).equals(victim) ? "futureblocks:glow_brick" : st);
                    Materials.refresh();
                    System.out.println("BBUITEST not in game " + Swapper.notInGame());
                }
                BuildBlueprintClient.setLocked(false);   // unplaced: the list shows the whole build, with the missing block in it
                Mc.setScreen(new MaterialsScreen(true));
            }
            case "help" -> Mc.setScreen(new HelpScreen(null, 3));
            case "picture" -> {   // build from a picture: a red square and a blue circle
                java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(60, 30, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < 30; y++) for (int x = 0; x < 60; x++) {
                    boolean sq = x < 28, circle = (x - 44) * (x - 44) + (y - 15) * (y - 15) < 13 * 13;
                    im.setRGB(x, y, sq ? 0xFFDC1E1E : circle ? 0xFF2850DC : 0x00000000);
                }
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                try { javax.imageio.ImageIO.write(im, "png", out); } catch (java.io.IOException e) { throw new RuntimeException(e); }
                Mc.setScreen(new PictureScreen(null, "test-picture.png", out.toByteArray()));
            }
            case "picture-check" -> {
                System.out.println("BBUITEST picture: " + (Mc.screen() instanceof PictureScreen ? ((PictureScreen) Mc.screen()).blocks() : -1) + " blocks");
                if (Mc.screen() instanceof PictureScreen) System.out.println("BBUITEST picture adjust: " + ((PictureScreen) Mc.screen()).testArt());
            }
            case "map-art" -> {   // the same picture as map art: 2 x 1 maps of carpets
                PictureScreen.testMode(2);
                java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(60, 30, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                for (int y = 0; y < 30; y++) for (int x = 0; x < 60; x++) im.setRGB(x, y, x < 28 ? 0xFFDC1E1E : ((x - 44) * (x - 44) + (y - 15) * (y - 15) < 169 ? 0xFF2850DC : 0xFFF0F0F0));
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                try { javax.imageio.ImageIO.write(im, "png", out); } catch (java.io.IOException e) { throw new RuntimeException(e); }
                Mc.setScreen(new PictureScreen(null, "test-map.png", out.toByteArray()));
            }
            case "map-check" -> {
                System.out.println("BBUITEST map art: " + (Mc.screen() instanceof PictureScreen ? ((PictureScreen) Mc.screen()).blocks() + " blocks " + ((PictureScreen) Mc.screen()).mapSize() : "-1"));
                PictureScreen.testMode(0);
            }
            case "tour" -> { Settings.tourDone = false; Mc.setScreen(new MaterialsScreen()); }   // a new player's first menu: the tour opens
            case "help-keys" -> {   // the shortcut page (and: did the tour open by itself?)
                System.out.println("BBUITEST tour: shown " + Settings.tourDone + " on " + (Mc.screen() == null ? "none" : Mc.screen().getClass().getSimpleName()));
                System.out.println("BBUITEST welcome key: " + Welcome.menuKey());
                Mc.setScreen(new HelpScreen(null, 8));
            }
            case "settings-extras" -> { SettingsScreen.more = false; SettingsScreen.extras = true; Mc.setScreen(new SettingsScreen(null)); }
            case "build-raw" -> {   // Extras on: raw materials view, layer map, scaffold hints
                SettingsScreen.extras = false;
                Settings.rawMats = true; Settings.layerMap = true; Settings.scaffold = true;
                Materials.refresh();
                java.util.Map<String, Integer> need = new java.util.LinkedHashMap<>();
                for (Materials.Row r : Materials.rows()) if (r.missing() > 0) need.put(r.id(), r.missing());
                StringBuilder sb = new StringBuilder();
                for (dev.buildblueprint.core.Recipes.Raw r : dev.buildblueprint.core.Recipes.breakDown(need, id -> !Materials.stackFor(id).isEmpty()))
                    sb.append(r.count()).append(' ').append(r.id).append(r.smelt ? " (smelt)" : "").append("; ");
                System.out.println("BBUITEST raw materials: " + sb);
                System.out.println("BBUITEST mistakes " + Mistakes.count() + ", scaffold " + Materials.scaffold().size() + ", layer map " + Materials.mapW() + "x" + Materials.mapD());
                MaterialsScreen.testRaw(true);
                Mc.setScreen(new MaterialsScreen(false));
            }
            case "world-extras" -> { MaterialsScreen.testRaw(false); Mc.setScreen(null); if (Mistakes.count() > 0) Mistakes.show(); }
            case "world-coop" -> { boolean was = Mistakes.showing(); Mistakes.stop(); System.out.println("BBUITEST mistakes: were showing " + was + ", after Stop fixing " + Mistakes.showing()); int m0 = Mistakes.count(); net.minecraft.core.BlockPos stray = strayBlock(); Settings.blankWorld = true; Materials.refresh(); int m1 = Mistakes.count(); Settings.blankWorld = false; Materials.refresh(); if (stray != null) net.minecraft.client.Minecraft.getInstance().level.setBlock(stray, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3); System.out.println("BBUITEST blank world: mistakes " + m0 + " -> " + m1 + " -> " + Mistakes.count()); System.out.println("BBUITEST dirt counts for grass: " + dev.buildblueprint.core.MaterialMap.sameBlock("minecraft:dirt", "minecraft:grass_block") + ", stone for grass: " + dev.buildblueprint.core.MaterialMap.sameBlock("minecraft:stone", "minecraft:grass_block")); Coop.set(2, 1); Materials.refresh(); System.out.println("BBUITEST co-op: " + Coop.where(BuildBlueprintClient.SESSION.blueprint()) + ", my blocks " + Materials.totalBlocks()); int strip = Materials.totalBlocks(); Coop.split = 1; Materials.refresh(); String fl = Coop.where(BuildBlueprintClient.SESSION.blueprint()) + " " + Materials.totalBlocks(); Coop.set(2, 0); Materials.refresh(); System.out.println("BBUITEST co-op roles: strips " + strip + ", floors " + fl + ", gatherer " + Materials.totalBlocks() + " (" + Coop.where(BuildBlueprintClient.SESSION.blueprint()) + "), code split " + CoopScreen.parseHeader("BBCOOP:1,2,3,2,1 BB1:x")[4] + "/" + CoopScreen.parseHeader("BBCOOP:1,2,3,2 BB1:x")[4]); Coop.split = 0; Coop.set(2, 1); Materials.refresh(); Mc.setScreen(null); }
            case "done-card" -> {
                Coop.off(); Settings.rawMats = false; Settings.layerMap = false; Settings.scaffold = false; Materials.refresh();
                Stats.completeAt = System.currentTimeMillis(); Stats.completeBlocks = Materials.totalBlocks(); Stats.completeMs = 754000; Stats.completePerMin = 23;
                Mc.setScreen(null);
            }
            case "replay" -> { ReplayScreen r = new ReplayScreen(null); Mc.setScreen(r); System.out.println("BBUITEST replay: " + r.testInfo()); }
            case "templates" -> Mc.setScreen(new TemplatesScreen(null).autoPick());
            case "remove" -> {   // take the least used block out of the build, show the list, then put it back
                Materials.refresh();
                var rows = Materials.rows();
                if (rows.isEmpty()) { System.out.println("BBUITEST nothing to remove"); return; }
                int before = BuildBlueprintClient.SESSION.blueprint().blockCount();
                int n = Swapper.remove(rows.get(rows.size() - 1).id());
                int after = BuildBlueprintClient.SESSION.blueprint().blockCount();
                boolean undone = BuildBlueprintClient.SESSION.undoSwap();
                System.out.println("BBUITEST removed " + n + " blocks (" + before + " -> " + after + "), undo " + undone + " -> " + BuildBlueprintClient.SESSION.blueprint().blockCount());
                Materials.refresh();
                Mc.setScreen(new MaterialsScreen(true));
            }
            case "inventory" -> {   // any container screen: the chest highlight hooks in here
                var pl = net.minecraft.client.Minecraft.getInstance().player;
                if (pl != null) Mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(pl));
            }
            default -> { if (world) { Copier.cancel(); Mc.setScreen(null); } System.out.println("BBUITEST done"); }
        }
    }
}
