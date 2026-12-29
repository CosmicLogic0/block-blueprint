package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.BlueprintCodec;
import dev.buildblueprint.core.BlueprintException;
import dev.buildblueprint.core.SchemCodec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Builds the player has pasted in, copied or sent from the app, saved on this computer in <home>/BlockBlueprint/builds.
 * Each file: line 1 = display name, line 2 = the blueprint data (the joined parts of the app's /buildblueprint load lines),
 * line 3 (not always there) = what that data doesn't carry: sign text, chest contents, item frames... (core/Extras).
 * Schematic files from other tools (.schem, .litematic, .nbt) in that folder, or in this game's WorldEdit / Litematica
 * schematic folders, are listed too and read straight from the file.
 */
public final class SavedBuilds {
    private SavedBuilds() {}

    public record Entry(String file, String name, String data, long modified) {}

    private static final Pattern LOAD = Pattern.compile("load\\s+([A-Za-z0-9_-]+)\\.(\\d+)\\.(\\d+)\\s+([A-Za-z0-9_=-]+)");
    // the last few builds looked at (keeping every one filled memory when you clicked through big builds)
    private static final Map<String, Blueprint> CACHE = new java.util.LinkedHashMap<String, Blueprint>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Blueprint> e) { return size() > 6; }
    };

    /**
     * Shared library: <home>/BlockBlueprint/builds. Every modpack / launcher on this PC uses the same folder,
     * and the desktop app's "Send to Minecraft" writes here, so it never has to find where the modpack is installed.
     */
    /** Starred builds (file names), kept in favorites.txt next to the saved builds. */
    public static java.util.Set<String> favorites() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        try {
            Path p = dir().resolve("favorites.txt");
            if (Files.exists(p)) for (String l : Files.readAllLines(p, java.nio.charset.StandardCharsets.UTF_8)) if (!l.trim().isEmpty()) out.add(l.trim());
        } catch (Exception ignored) {}
        return out;
    }
    /** Stars or unstars a build. Returns true if it's a favorite now. */
    public static boolean toggleFavorite(Entry e) {
        java.util.Set<String> f = favorites();
        boolean now = !f.remove(e.file());
        if (now) f.add(e.file());
        try { Files.write(dir().resolve("favorites.txt"), String.join("\n", f).getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception ignored) {}
        return now;
    }

    public static Path dir() {
        Path d = java.nio.file.Paths.get(System.getProperty("user.home"), "BlockBlueprint", "builds");
        try { Files.createDirectories(d); } catch (IOException e) { return legacyDir(); }
        return d;
    }

    /** Opens the builds folder in Explorer, Finder or the Linux file manager. Files put there show up in Saved builds. */
    public static boolean openFolder() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), path = dir().toAbsolutePath().toString();
        String[] cmd = os.contains("win") ? new String[]{"explorer.exe", path} : os.contains("mac") ? new String[]{"/usr/bin/open", path} : new String[]{"xdg-open", path};
        try { new ProcessBuilder(cmd).start(); return true; } catch (Exception e) { return false; }
    }

    /** Where older versions kept builds (inside this instance's config folder). Still read so nothing is lost. */
    private static Path legacyDir() {
        Path d = FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("builds");
        try { Files.createDirectories(d); } catch (IOException ignored) {}
        return d;
    }

    private static Path pathOf(Entry e) { return java.nio.file.Paths.get(e.file()); }

    public static List<Entry> list() {
        List<Entry> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        Path shared = dir(), old = legacyDir();
        for (Path folder : shared.equals(old) ? java.util.Collections.singletonList(shared) : java.util.Arrays.asList(shared, old)) {
            try (var s = Files.list(folder)) {
                for (Path p : (Iterable<Path>) s::iterator) {
                    if (SchemCodec.isSchematicFile(p.getFileName().toString())) { addSchematic(out, seen, p); continue; }
                    if (!p.getFileName().toString().endsWith(".bbp")) continue;
                    try {
                        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
                        if (lines.size() < 2) continue;
                        String data = lines.get(1).trim();
                        if (!seen.add(data)) continue;   // same build in both folders: show it once
                        out.add(new Entry(p.toString(), lines.get(0).trim(), data, Files.getLastModifiedTime(p).toMillis()));
                    } catch (IOException ignored) {}
                }
            } catch (IOException ignored) {}
        }
        for (Path folder : schematicFolders()) {
            try (java.util.stream.Stream<Path> s = Files.walk(folder, 4)) {   // subfolders too (a few levels deep)
                for (Path p : (Iterable<Path>) s::iterator) if (Files.isRegularFile(p) && SchemCodec.isSchematicFile(p.getFileName().toString())) addSchematic(out, seen, p);
            } catch (IOException ignored) {}
        }
        out.sort((a, b) -> Long.compare(b.modified(), a.modified()));
        return out;
    }

    /** Where other tools keep schematics for this game folder: WorldEdit and Litematica. Their files are listed too, subfolders included. */
    private static List<Path> schematicFolders() {
        List<Path> out = new ArrayList<>();
        Path cfg = FabricLoader.getInstance().getConfigDir(), game = cfg.getParent();
        Path[] all = {cfg.resolve("worldedit").resolve("schematics"), game == null ? null : game.resolve("schematics")};
        for (Path p : all) if (p != null && Files.isDirectory(p)) out.add(p);
        return out;
    }

    /** Schematic files (.schem, .litematic, .nbt) are read straight from the file; their data is "file:<path>". */
    private static final String FILE = "file:";

    public static boolean isFile(Entry e) { return e.data().startsWith(FILE); }

    private static void addSchematic(List<Entry> out, java.util.Set<String> seen, Path p) {
        try {
            String abs = p.toAbsolutePath().toString();
            if (!Files.isRegularFile(p) || !seen.add(FILE + abs)) return;
            String fn = p.getFileName().toString();
            out.add(new Entry(p.toString(), pretty(fn.substring(0, fn.lastIndexOf('.'))), FILE + abs, Files.getLastModifiedTime(p).toMillis()));
        } catch (IOException ignored) {}
    }

    /**
     * Puts a schematic file (dropped on the game window, or downloaded from a link) into the builds folder, after checking
     * Build Blueprint can read it. Returns the build's name.
     */
    public static String importFile(String fileName, byte[] data) throws BlueprintException, IOException {
        String fn = fileName == null ? "" : fileName.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        int q = fn.indexOf('?'); if (q >= 0) fn = fn.substring(0, q);
        String base = fn.contains(".") ? fn.substring(0, fn.lastIndexOf('.')) : fn;
        if (base.trim().isEmpty()) base = "Imported build";
        String ext = SchemCodec.isSchematicFile(fn) ? fn.substring(fn.lastIndexOf('.')).toLowerCase(java.util.Locale.ROOT) : ".schem";
        Blueprint bp = SchemCodec.read(data, pretty(base));   // throws a friendly message when it isn't a build file
        if (bp.blockCount() == 0) throw new BlueprintException("That file has no blocks in it.");
        Path d = dir(), p = d.resolve(base + ext);
        for (int i = 2; Files.exists(p); i++) p = d.resolve(base + " (" + i + ")" + ext);
        Files.write(p, data);
        return pretty(base);
    }

    /** "my_cool-house" -> "My Cool House" (schematic file names as display names). */
    static String pretty(String file) {
        StringBuilder b = new StringBuilder();
        boolean up = true;
        for (char c : file.replace('_', ' ').replace('-', ' ').trim().toCharArray()) {
            b.append(up ? Character.toUpperCase(c) : c);
            up = c == ' ';
        }
        return b.length() == 0 ? "Schematic" : b.toString().replaceAll(" +", " ");
    }

    private static Blueprint readSchematic(Entry e) throws BlueprintException {
        Path p = pathOf(e);
        try {
            if (Files.size(p) > 2_000_000_000L) throw new BlueprintException("That schematic file is too big.");   // what Java can read in one go
            return SchemCodec.read(Files.readAllBytes(p), e.name());
        } catch (IOException ex) {
            throw new BlueprintException("Couldn't read " + p.getFileName() + ".");
        }
    }

    /** Saves a build as a .schem file in <home>/BlockBlueprint/schematics, for WorldEdit, Litematica, Axiom and other tools. */
    public static Path exportSchem(Blueprint bp) throws IOException { return export(bp, "schem"); }

    /** Saves the build as a .schem, .litematic or .nbt file in BlockBlueprint/schematics in your user folder. */
    public static Path export(Blueprint bp, String format) throws IOException {
        Path d = java.nio.file.Paths.get(System.getProperty("user.home"), "BlockBlueprint", "schematics");
        Files.createDirectories(d);
        String slug = (bp.name == null ? "" : bp.name).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        if (slug.isEmpty()) slug = "build";
        Path p = d.resolve(slug + "." + format);
        for (int i = 2; Files.exists(p); i++) p = d.resolve(slug + "_" + i + "." + format);
        Files.write(p, SchemCodec.write(bp, format, SchemCodec.dataVersion()));
        return p;
    }

    public static Blueprint blueprint(Entry e) throws BlueprintException {
        String key = isFile(e) ? e.data() + "@" + e.modified() : e.data() + "@" + e.file();
        Blueprint bp = CACHE.get(key);
        if (bp == null) {
            try { bp = isFile(e) ? readSchematic(e) : dev.buildblueprint.core.Extras.decode(BlueprintCodec.decode(e.data()), extras(e)); }
            catch (OutOfMemoryError oom) {   // a really big build: say what to do instead of crashing
                CACHE.clear();
                throw new BlueprintException("That build is too big for the memory Minecraft has. Give Minecraft more memory (RAM) in your launcher, then try again.");
            }
            CACHE.put(key, bp);
        }
        return bp;
    }

    /**
     * Reads pasted text: one or more "/buildblueprint load id.part.total data" lines (in any order, extra text ignored).
     * Returns the joined blueprint data, or throws with a friendly message.
     */
    public static String parsePasted(String text) throws BlueprintException {
        if (text != null && text.contains("BB1:")) return fromAppCode(text);
        Matcher m = LOAD.matcher(text == null ? "" : text);
        Map<String, TreeMap<Integer, String>> byId = new HashMap<>();
        Map<String, Integer> totals = new HashMap<>();
        String last = null;
        while (m.find()) {
            String id = m.group(1);
            byId.computeIfAbsent(id, k -> new TreeMap<>()).put(Integer.parseInt(m.group(2)), m.group(4));
            totals.put(id, Integer.parseInt(m.group(3)));
            last = id;
        }
        if (last == null) throw new BlueprintException("Nothing to paste. Copy a build code (BB1:...) or the app's Export > \"Copy all\" lines, then paste here.");
        TreeMap<Integer, String> parts = byId.get(last);
        int total = totals.get(last);
        if (parts.size() < total) throw new BlueprintException("Only " + parts.size() + " of " + total + " parts were pasted. Use \"Copy all\" in the app.");
        String joined = String.join("", parts.values());
        BlueprintCodec.decode(joined); // validates
        return joined;
    }

    private static final Pattern BB1 = Pattern.compile("BB1:([A-Za-z0-9_-]+)");

    /** A "BB1:..." share code from the app (or from Copy in this mod) -> blueprint data. */
    public static String fromAppCode(String text) throws BlueprintException {
        Matcher m = BB1.matcher(text.replaceAll("\\s+", ""));
        if (!m.find()) throw new BlueprintException("That isn't a build code.");
        String json;
        try {
            byte[] z = java.util.Base64.getUrlDecoder().decode(m.group(1));
            java.util.zip.Inflater inf = new java.util.zip.Inflater(true);
            inf.setInput(z);
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            while (!inf.finished()) { int n = inf.inflate(buf); if (n == 0 && inf.needsInput()) break; o.write(buf, 0, n); if (o.size() > 2_000_000_000) throw new BlueprintException("That build is too big."); }
            inf.end();
            json = new String(o.toByteArray(), StandardCharsets.UTF_8);
        } catch (BlueprintException e) { throw e; } catch (Exception e) { throw new BlueprintException("That build code is broken - copy it again."); }
        try {
            com.google.gson.JsonObject root = new com.google.gson.JsonParser().parse(json).getAsJsonObject();
            com.google.gson.JsonArray blocks = root.getAsJsonArray("blocks");
            String name = root.has("name") ? root.get("name").getAsString() : "Imported build";
            if (blocks == null || blocks.size() == 0) throw new BlueprintException("That build code has no blocks in it.");
            int[] mn = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, mx = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            List<int[]> pos = new ArrayList<>(); List<String> st = new ArrayList<>();
            for (var el : blocks) {
                var a = el.getAsJsonArray();
                int[] p = {(int) Math.round(a.get(0).getAsDouble()), (int) Math.round(a.get(1).getAsDouble()), (int) Math.round(a.get(2).getAsDouble())};
                String id = a.get(3).getAsString(), label = a.size() > 4 ? a.get(4).getAsString() : "default";
                int r = a.size() > 5 && !a.get(5).isJsonNull() ? a.get(5).getAsInt() : 0;
                String state = (id.contains(":") ? id : "minecraft:" + id) + (label.isEmpty() || label.equals("default") ? "" : "[" + label + "]");
                if (r != 0) state = dev.buildblueprint.core.StateRotator.rotate(state, ((r % 4) + 4) % 4);
                pos.add(p); st.add(state);
                for (int i = 0; i < 3; i++) { mn[i] = Math.min(mn[i], p[i]); mx[i] = Math.max(mx[i], p[i]); }
            }
            int sx = mx[0] - mn[0] + 1, sy = mx[1] - mn[1] + 1, sz = mx[2] - mn[2] + 1;
            if ((long) sx * sy * sz > 2_000_000_000L) throw new BlueprintException("That build is too big.");
            Map<String, Integer> idx = new HashMap<>(); List<String> pal = new ArrayList<>();
            int[] cells = new int[sx * sy * sz];
            for (int i = 0; i < pos.size(); i++) {
                int[] p = pos.get(i);
                Integer k = idx.get(st.get(i));
                if (k == null) { pal.add(st.get(i)); k = pal.size(); idx.put(st.get(i), k); }
                cells[((p[1] - mn[1]) * sz + (p[2] - mn[2])) * sx + (p[0] - mn[0])] = k;
            }
            return BlueprintCodec.encode(new Blueprint(name, sx, sy, sz, pal.toArray(new String[0]), cells));
        } catch (BlueprintException e) { throw e; } catch (Exception e) { throw new BlueprintException("That build code couldn't be read."); }
    }

    public static Entry save(String name, String data) throws IOException {
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        if (slug.isEmpty()) slug = "build";
        Path p = dir().resolve(slug + ".bbp");
        for (int i = 2; Files.exists(p); i++) p = dir().resolve(slug + "_" + i + ".bbp");
        Files.write(p, (name + "\n" + data + "\n").getBytes(StandardCharsets.UTF_8));
        return new Entry(p.toString(), name, data, System.currentTimeMillis());
    }

    /** Saves a build with its sign text, chest contents, item frames and the rest. */
    public static Entry save(String name, Blueprint bp) throws IOException {
        Entry e = save(name, BlueprintCodec.encode(bp));
        if (!bp.entities.isEmpty() || !bp.details.isEmpty())
            Files.write(pathOf(e), (name + "\n" + e.data() + "\n" + dev.buildblueprint.core.Extras.encode(bp) + "\n").getBytes(StandardCharsets.UTF_8));
        return e;
    }
    /** Line 3 of a saved build ("" when it has none). */
    private static String extras(Entry e) {
        try { List<String> l = Files.readAllLines(pathOf(e), StandardCharsets.UTF_8); return l.size() > 2 ? l.get(2).trim() : ""; } catch (Exception ex) { return ""; }
    }

    public static void rename(Entry e, String name) throws IOException {
        if (isFile(e)) {   // schematic files: rename the file itself, keeping its ending
            Path p = pathOf(e);
            String fn = p.getFileName().toString(), safe = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
            Path to = p.resolveSibling((safe.isEmpty() ? "build" : safe) + fn.substring(fn.lastIndexOf('.')));
            if (Files.exists(to)) throw new IOException("There's already a file called " + to.getFileName() + ".");
            Files.move(p, to);
            return;
        }
        String more = extras(e);
        Files.write(pathOf(e), (name + "\n" + e.data() + "\n" + (more.isEmpty() ? "" : more + "\n")).getBytes(StandardCharsets.UTF_8));
    }

    public static void delete(Entry e) throws IOException {
        if (isFile(e)) {   // only delete schematics in our own folder, never WorldEdit's or Litematica's
            Path parent = pathOf(e).toAbsolutePath().getParent();
            if (parent == null || !(parent.equals(dir().toAbsolutePath()) || parent.equals(legacyDir().toAbsolutePath())))
                throw new IOException("That file belongs to WorldEdit or Litematica. Delete it from " + parent + " instead.");
        }
        Files.deleteIfExists(pathOf(e));
    }
}
