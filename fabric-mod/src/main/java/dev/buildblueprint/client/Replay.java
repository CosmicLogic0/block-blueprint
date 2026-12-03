package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Build replay: remembers the order you placed the blocks of a placed build (from the checks Materials does), so the
 * build menu's Replay can show it going up block by block, like a timelapse. Kept in
 * config/buildblueprint/replays, one small file per placed build, so it survives restarts.
 * Blocks that were already there when the build was placed come first; blocks never seen being placed come last,
 * bottom layer first.
 */
public final class Replay {
    private Replay() {}

    private static final int MAGIC = 0x42425231;   // "BBR1"
    private static String key = "";
    private static int vol;
    private static int[] order = new int[0];      // cell indexes, in the order they were placed
    private static int n, before;                   // how many recorded; how many of those were there from the start
    private static boolean[] seen = new boolean[0];
    private static boolean dirty;
    private static long lastSave;

    private static Blueprint curBp; private static int cx, cy, cz;
    /** The placed build now: start its replay, or pick up the one saved for it (when it's another build or spot). */
    static void ensure(Blueprint bp, int ox, int oy, int oz) {
        if (bp == curBp && ox == cx && oy == cy && oz == cz) return;
        curBp = bp; cx = ox; cy = oy; cz = oz;
        begin(bp, ox, oy, oz);
    }

    private static void begin(Blueprint bp, int ox, int oy, int oz) {
        save();
        key = (bp.name == null ? "" : bp.name) + "|" + bp.sx + "x" + bp.sy + "x" + bp.sz + "@" + ox + "," + oy + "," + oz + "|" + bp.blockCount();
        vol = bp.sx * bp.sy * bp.sz;
        order = new int[64]; n = 0; before = 0; seen = new boolean[vol]; dirty = false;
        load();
    }

    /** Seen done on the first look (already there): it shows from the start. */
    static void already(int idx) {
        if (idx < 0 || idx >= vol || seen[idx]) return;
        if (before == n) { add(idx); before = n; } else add(idx);
    }

    /** Just placed. */
    static void placed(int idx) { if (idx >= 0 && idx < vol && !seen[idx]) add(idx); }

    private static void add(int idx) {
        if (n == order.length) order = java.util.Arrays.copyOf(order, Math.max(64, n * 2));
        order[n++] = idx; seen[idx] = true; dirty = true;
    }

    /** Saves now and then (and when another build is placed). */
    static void tick() { if (dirty && System.currentTimeMillis() - lastSave > 30_000) save(); }

    /** How many blocks have a place in the replay (placed while you played). */
    public static int recorded() { return n - before; }

    /**
     * The whole order for this build: recorded blocks first (the ones already there at the start before them), then the
     * build's other blocks bottom layer first. Null when no build is placed.
     */
    public static int[] fullOrder(Blueprint bp) {
        if (bp == null || bp.sx * bp.sy * bp.sz != vol || key.isEmpty()) return null;
        int[] out = new int[bp.blockCount()];
        int k = 0;
        boolean[] in = new boolean[vol];
        for (int i = 0; i < n && k < out.length; i++) if (bp.cells[order[i]] != 0 && !in[order[i]]) { in[order[i]] = true; out[k++] = order[i]; }
        for (int i = 0; i < vol && k < out.length; i++) if (bp.cells[i] != 0 && !in[i]) out[k++] = i;   // cells are layer by layer (y first)
        return out;
    }
    /** Every block of the build, bottom layer first (no record). */
    public static int[] layerOrder(Blueprint bp) {
        int[] out = new int[bp.blockCount()];
        int k = 0;
        for (int i = 0; i < bp.cells.length && k < out.length; i++) if (bp.cells[i] != 0) out[k++] = i;
        return out;
    }
    /** How many of fullOrder's first blocks were there from the start. */
    public static int startCount() { return before; }

    private static Path file() {
        String h = Integer.toHexString(key.hashCode()) + "_" + key.replaceAll("[^A-Za-z0-9]", "").toLowerCase(java.util.Locale.ROOT);
        if (h.length() > 60) h = h.substring(0, 60);
        return FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("replays").resolve(h + ".bbr");
    }

    private static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) return;
            try (DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(Files.readAllBytes(f)))) {
                if (in.readInt() != MAGIC || !in.readUTF().equals(key)) return;
                int b = in.readInt(), m = in.readInt();
                if (m < 0 || m > vol || b < 0 || b > m) return;
                for (int i = 0; i < m; i++) { int idx = in.readInt(); if (idx >= 0 && idx < vol && !seen[idx]) add(idx); }
                before = Math.min(b, n);
                dirty = false;
            }
        } catch (Exception e) { n = 0; before = 0; seen = new boolean[vol]; }
    }

    static void save() {
        if (!dirty || key.isEmpty()) return;
        dirty = false; lastSave = System.currentTimeMillis();
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            DataOutputStream o = new DataOutputStream(b);
            o.writeInt(MAGIC); o.writeUTF(key); o.writeInt(before); o.writeInt(n);
            for (int i = 0; i < n; i++) o.writeInt(order[i]);
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.write(f, b.toByteArray());
        } catch (Exception e) { System.out.println("[Build Blueprint] couldn't save the replay: " + e); }
    }
}
