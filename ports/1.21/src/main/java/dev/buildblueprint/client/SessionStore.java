package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.BlueprintCodec;
import dev.buildblueprint.core.Extras;
import dev.buildblueprint.core.Session;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Remembers the blueprint you were building in each world (position, layer, placed or not, swaps, rotation) so it
 * is still there when you leave and come back. One small file per world / server in config/buildblueprint/worlds.
 * You can have more than one build in a world: the others are put aside in files next to it (<world>.b1, .b2 ...),
 * each with its own spot, layer and progress. The one you are working on is always the plain <world> file.
 */
public final class SessionStore {
    private SessionStore() {}

    private static Object level;
    private static int wait = -1, tick;
    private static String lastKey, lastPrint = "";
    private static boolean dirty;

    public static void dirty() { dirty = true; }

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("saving your blueprint", () -> tick(mc))); }

    /** A name for the current world: the save name in singleplayer, the server address in multiplayer. */
    static String key(Minecraft mc) {
        try {
            if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) return "sp_" + mc.getSingleplayerServer().getWorldData().getLevelName();
            if (mc.getCurrentServer() != null) return "mp_" + mc.getCurrentServer().ip;
            // joined without the server list (from the launcher, or a LAN world on older versions): go by its address
            if (mc.level != null && mc.getConnection() != null) return "mp_" + mc.getConnection().getConnection().getRemoteAddress();
        } catch (Exception ignored) {}
        return null;
    }

    private static Path file(String key) {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("worlds");
        try { Files.createDirectories(d); } catch (Exception ignored) {}
        return d.resolve(key.replaceAll("[^A-Za-z0-9._-]+", "_") + ".properties");
    }

    private static void tick(Minecraft mc) {
        Session s = BuildBlueprintClient.SESSION;
        if (mc.level != level) {
            if (level != null && lastKey != null) { save(lastKey); s.clear(); }   // left the world: keep it for next time
            level = mc.level; lastKey = null; lastPrint = "";
            wait = mc.level != null ? 40 : -1;                                     // let the world settle first
            return;
        }
        if (mc.level == null || mc.player == null) return;
        if (wait > 0 && --wait == 0) { lastKey = key(mc); if (lastKey != null && !s.loaded()) restore(lastKey, true); return; }
        if (lastKey == null || ++tick % 100 != 0) return;                         // every 5 seconds
        if (s.loaded() && s.locked) ProgressLog.update(s.blueprint().name, lastKey, Materials.wholePlaced(), Materials.wholeTotal(), Stats.activeMs());
        String print = s.loaded() ? System.identityHashCode(s.blueprint()) + ":" + s.ox + "," + s.oy + "," + s.oz + ":" + s.layer + ":" + s.locked : "none";
        if (dirty || !print.equals(lastPrint)) { save(lastKey); lastPrint = print; dirty = false; }
        else if (tick % 1200 == 0 && Materials.progressChanged()) saveProgress(lastKey);   // the progress, once a minute when it changed
    }

    private static Path progressFile(String key) { Path f = file(key); return f.resolveSibling(f.getFileName().toString().replace(".properties", ".progress")); }

    /** How far the build got, block by block (squeezed small), so the progress is right even for parts out of sight. */
    private static void saveProgress(String key) {
        try {
            byte[] st = Materials.progress();
            Path f = progressFile(key);
            if (st == null) { Files.deleteIfExists(f); return; }
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            try (java.util.zip.DeflaterOutputStream d = new java.util.zip.DeflaterOutputStream(o)) { d.write(st); }
            Files.write(f, o.toByteArray());
        } catch (Exception ignored) {}
    }

    private static byte[] loadProgress(String key) {
        try {
            Path f = progressFile(key);
            if (!Files.exists(f)) return null;
            try (java.util.zip.InflaterInputStream in = new java.util.zip.InflaterInputStream(Files.newInputStream(f))) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                return o.toByteArray();
            }
        } catch (Exception e) { return null; }
    }

    private static void save(String key) {
        Session s = BuildBlueprintClient.SESSION;
        try {
            Path f = file(key);
            if (!s.loaded()) { Files.deleteIfExists(f); Files.deleteIfExists(progressFile(key)); return; }
            Properties p = new Properties();
            p.setProperty("data", BlueprintCodec.encode(s.blueprint()));
            p.setProperty("extras", Extras.encode(s.blueprint()));   // sign text, chest items, item frames... (the code above doesn't carry them)
            p.setProperty("x", "" + s.ox); p.setProperty("y", "" + s.oy); p.setProperty("z", "" + s.oz);
            p.setProperty("name", s.blueprint().name == null ? "Build" : s.blueprint().name);
            p.setProperty("percent", "" + percent());
            p.setProperty("coop", Coop.parts + "," + Coop.me + "," + Coop.split);
            p.setProperty("layer", "" + s.layer); p.setProperty("locked", "" + s.locked);
            try (Writer w = Files.newBufferedWriter(f)) { p.store(w, "Build Blueprint: the blueprint you were building here"); }
        } catch (Exception ignored) {}
        saveProgress(key);
    }

    private static int percent() {
        int all = Materials.wholeTotal();
        return all <= 0 ? 0 : (int) Math.min(100, Math.floor(Materials.wholePlaced() * 100.0 / all));
    }

    // ---- more than one build in a world ----

    /** A build of this world that's put aside. */
    public static final class Slot {
        public final String file, name; public final int percent, x, y, z; public final boolean placed;
        Slot(String file, String name, int percent, int x, int y, int z, boolean placed) { this.file = file; this.name = name; this.percent = percent; this.x = x; this.y = y; this.z = z; this.placed = placed; }
    }
    private static final int MAX_SLOTS = 50;
    private static Path slotFile(String key, int n) { Path f = file(key); return f.resolveSibling(f.getFileName().toString().replace(".properties", ".b" + n + ".properties")); }
    private static Path progressOf(Path f) { return f.resolveSibling(f.getFileName().toString().replace(".properties", ".progress")); }
    private static int num(Properties p, String k) { try { return Integer.parseInt(p.getProperty(k, "0")); } catch (NumberFormatException e) { return 0; } }

    /** The other builds in this world. */
    public static java.util.List<Slot> others() {
        java.util.List<Slot> out = new java.util.ArrayList<>();
        if (lastKey == null) return out;
        for (int i = 1; i <= MAX_SLOTS; i++) {
            Path f = slotFile(lastKey, i);
            if (!Files.exists(f)) continue;
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(f)) { p.load(r); } catch (Exception e) { continue; }
            out.add(new Slot(f.toString(), p.getProperty("name", "Build"), num(p, "percent"), num(p, "x"), num(p, "y"), num(p, "z"), "true".equals(p.getProperty("locked"))));
        }
        return out;
    }

    private static void move(Path from, Path to) throws java.io.IOException { if (Files.exists(from)) Files.move(from, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING); else Files.deleteIfExists(to); }

    /** Puts the build you're working on aside (it keeps its spot, layer and progress). False when it couldn't be saved: then nothing changes. */
    public static boolean putAside() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || lastKey == null) return false;
        Path free = null;
        for (int i = 1; i <= MAX_SLOTS && free == null; i++) if (!Files.exists(slotFile(lastKey, i))) free = slotFile(lastKey, i);
        if (free == null) { Chat.warn("There are already " + MAX_SLOTS + " builds in this world. Remove one first (build menu > Builds here)."); return false; }
        Path main = file(lastKey);
        try {
            Files.deleteIfExists(main);
            save(lastKey);
            if (!Files.exists(main)) return false;   // the disk is full or locked: keep the build where it is
            move(progressOf(main), progressOf(free));
            Files.move(main, free);
        } catch (Exception e) { return false; }
        s.clear(); lastPrint = "none"; dirty = false;
        Materials.refresh();
        return true;
    }

    /** Before another build is loaded: a placed build stays in this world, put aside. False = it couldn't be kept, so don't load over it. */
    public static boolean makeRoom() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || !s.locked || lastKey == null) return true;
        String name = s.blueprint().name;
        if (!putAside()) { Chat.warn("Couldn't put \"" + name + "\" aside, so the other build wasn't loaded."); return false; }
        Chat.say("\"" + name + "\" is still in this world: build menu > Builds here to go back to it.");
        return true;
    }

    /** Goes on with another build of this world; the one you were on is put aside. */
    public static boolean switchTo(Slot slot) {
        if (lastKey == null || !Files.exists(java.nio.file.Paths.get(slot.file))) return false;
        if (BuildBlueprintClient.SESSION.loaded() && !putAside()) { Chat.warn("Couldn't save the build you're on, so nothing was switched."); return false; }
        Path from = java.nio.file.Paths.get(slot.file), main = file(lastKey);
        try { move(progressOf(from), progressOf(main)); move(from, main); } catch (Exception e) { Chat.warn("Couldn't open that build."); return false; }
        restore(lastKey, false);
        Coop.off();   // co-op belongs to one build: bring back how this one was split
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(main)) {
            p.load(r);
            String[] c = p.getProperty("coop", "").split(",");
            if (c.length == 3) { Coop.set(Integer.parseInt(c[0]), Integer.parseInt(c[1])); Coop.split = Integer.parseInt(c[2]); }
        } catch (Exception ignored) {}
        Materials.refresh();
        return BuildBlueprintClient.SESSION.loaded();
    }

    /** Takes a put-aside build out of this world (it stays in Saved builds). */
    public static void forget(Slot slot) {
        Path f = java.nio.file.Paths.get(slot.file);
        try { Files.deleteIfExists(f); Files.deleteIfExists(progressOf(f)); } catch (Exception ignored) {}
    }

    private static void restore(String key, boolean back) {
        try {
            Path f = file(key);
            if (!Files.exists(f)) return;
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(f)) { p.load(r); }
            Blueprint bp = Extras.decode(BlueprintCodec.decode(p.getProperty("data")), p.getProperty("extras", ""));
            BuildBlueprintClient.SESSION.restore(bp, Integer.parseInt(p.getProperty("x")), Integer.parseInt(p.getProperty("y")), Integer.parseInt(p.getProperty("z")),
                    Integer.parseInt(p.getProperty("layer", "-1")), Boolean.parseBoolean(p.getProperty("locked", "false")));
            Materials.restoreProgress(loadProgress(key));
            Materials.refresh();
            if (!back) { Chat.ok("Now building \"" + bp.name + "\"" + (BuildBlueprintClient.SESSION.locked ? "." : " - move it, then Place it.")); return; }
            Chat.ok("Welcome back! Your blueprint \"" + bp.name + "\" is still here" + (BuildBlueprintClient.SESSION.locked ? " (placed)." : " - move it, then Place it.") + " Page Up for the menu.");
        } catch (Exception e) {
            Chat.warn("Couldn't bring back the blueprint you had here last time.");
        }
    }
}
