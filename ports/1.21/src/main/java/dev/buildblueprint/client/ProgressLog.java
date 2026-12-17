package dev.buildblueprint.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * How far along each build is, in each world: % done and time spent building. Shown in Saved builds.
 * Kept in config/buildblueprint/progress.txt, one line per build and world.
 */
public final class ProgressLog {
    private ProgressLog() {}

    /** One build in one world. */
    public static final class Row {
        public final String build, world; public final int percent; public final long ms, updated;
        Row(String build, String world, int percent, long ms, long updated) { this.build = build; this.world = world; this.percent = percent; this.ms = ms; this.updated = updated; }
    }

    private static Map<String, Row> rows;
    private static String sessionKey;
    private static long sessionBase;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("progress.txt"); }
    private static String key(String build, String world) { return build.toLowerCase(java.util.Locale.ROOT) + "\t" + world; }

    private static Map<String, Row> rows() {
        if (rows != null) return rows;
        rows = new LinkedHashMap<>();
        try {
            if (Files.exists(file())) for (String l : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
                String[] p = l.split("\t");
                if (p.length < 5) continue;
                try { rows.put(key(p[0], p[1]), new Row(p[0], p[1], Integer.parseInt(p[2]), Long.parseLong(p[3]), Long.parseLong(p[4]))); } catch (NumberFormatException ignored) {}
            }
        } catch (Exception ignored) {}
        return rows;
    }

    /** Called every few seconds while a placed build is loaded. activeMs = time building it since it was loaded this time. */
    public static void update(String build, String world, int done, int total, long activeMs) {
        if (build == null || world == null || total <= 0) return;
        build = build.replace('\t', ' ').replace('\n', ' ');
        String k = key(build, world);
        Row old = rows().get(k);
        if (!k.equals(sessionKey)) { sessionKey = k; sessionBase = old == null ? 0 : old.ms; }
        int pct = (int) Math.min(100, Math.floor(done * 100.0 / total));
        Row now = new Row(build, world, pct, sessionBase + activeMs, System.currentTimeMillis());
        if (old != null && old.percent == now.percent && now.ms - old.ms < 30000) return;   // nothing worth writing
        rows.put(k, now);
        save();
    }

    private static void save() {
        StringBuilder sb = new StringBuilder();
        for (Row r : rows.values()) sb.append(r.build).append('\t').append(r.world).append('\t').append(r.percent).append('\t').append(r.ms).append('\t').append(r.updated).append('\n');
        try { Files.createDirectories(file().getParent()); Files.write(file(), sb.toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) {}
    }

    /** Every world this build was started in, most recent first. */
    public static java.util.List<Row> of(String build) {
        java.util.List<Row> out = new java.util.ArrayList<>();
        for (Row r : rows().values()) if (r.build.equalsIgnoreCase(build)) out.add(r);
        out.sort((a, b) -> Long.compare(b.updated, a.updated));
        return out;
    }

    /** "my world" for "sp_my world", the address for a server. */
    public static String worldName(String world) {
        return world.startsWith("sp_") || world.startsWith("mp_") ? world.substring(3) : world;
    }
}
