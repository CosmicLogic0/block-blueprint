package dev.buildblueprint.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** An immutable 3D grid of block states. Local axes: +x east, +y up, +z south. */
public final class Blueprint {
    public final String name;
    public final int sx, sy, sz;
    /** Block-state strings, e.g. "minecraft:oak_stairs[facing=north,half=bottom]". */
    public final String[] palette;
    /** 0 = air, n = palette[n-1]. Index = (y * sz + z) * sx + x. */
    public final int[] cells;
    /** Decorations that are entities, not blocks: item frames, glow item frames, paintings and armor stands (from schematics). */
    public final java.util.List<Ent> entities;

    /** One decoration entity. x/y/z are inside the build box (0..sx etc., not whole blocks); item is what an item frame holds. */
    public static final class Ent {
        public final String type, item;
        public final double x, y, z;
        public final float yaw;
        public Ent(String type, double x, double y, double z, float yaw, String item) {
            this.type = type; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.item = item;
        }
        /** The item you place it with: item frame, glow item frame, painting or armor stand. */
        public String itemId() { return type; }
    }

    /** Entity ids Build Blueprint keeps: decorations, boats and minecarts (mobs and the like are left out). */
    public static boolean keptEntity(String id) {
        return "minecraft:item_frame".equals(id) || "minecraft:glow_item_frame".equals(id) || "minecraft:painting".equals(id) || "minecraft:armor_stand".equals(id)
                || vehicle(id);
    }

    /** A boat, raft or minecart you can place yourself (not command block or spawner minecarts). */
    public static boolean vehicle(String id) {
        if (id == null || !id.startsWith("minecraft:")) return false;
        String p = id.substring(10);
        return p.endsWith("boat") || p.endsWith("_raft") || p.equals("minecart") || p.equals("chest_minecart") || p.equals("furnace_minecart")
                || p.equals("hopper_minecart") || p.equals("tnt_minecart");
    }

    /** Is the entity in the world (its id) the kind the build wants? Before 1.21.2 every boat was "minecraft:boat" / "minecraft:chest_boat". */
    public static boolean sameEntity(String want, String have) {
        if (want.equals(have)) return true;
        boolean chest = want.endsWith("chest_boat") || want.endsWith("chest_raft");
        if (have.equals("minecraft:boat")) return !chest && (want.endsWith("_boat") || want.endsWith("_raft"));
        if (have.equals("minecraft:chest_boat")) return chest;
        return false;
    }

    public Blueprint(String name, int sx, int sy, int sz, String[] palette, int[] cells) {
        this(name, sx, sy, sz, palette, cells, java.util.Collections.<Ent>emptyList());
    }

    public Blueprint(String name, int sx, int sy, int sz, String[] palette, int[] cells, java.util.List<Ent> entities) {
        this(name, sx, sy, sz, palette, cells, entities, java.util.Collections.<Detail>emptyList());
    }

    public Blueprint(String name, int sx, int sy, int sz, String[] palette, int[] cells, java.util.List<Ent> entities, java.util.List<Detail> details) {
        this.name = name; this.sx = sx; this.sy = sy; this.sz = sz; this.palette = palette; this.cells = cells;
        this.entities = entities == null ? java.util.Collections.<Ent>emptyList() : entities;
        this.details = details == null ? java.util.Collections.<Detail>emptyList() : details;
    }

    /** Extra things a block holds that its block state doesn't say: sign text, what's in a chest, a banner's pattern. */
    public final java.util.List<Detail> details;

    /** One block's extra details. kind is SIGN (lines = the text, front then back), ITEMS (lines = "12 minecraft:iron_ingot") or BANNER (lines = "red cross"). */
    public static final class Detail {
        public static final String SIGN = "sign", ITEMS = "items", BANNER = "banner";
        public final int x, y, z;
        public final String kind;
        public final String[] lines;
        public Detail(int x, int y, int z, String kind, String[] lines) { this.x = x; this.y = y; this.z = z; this.kind = kind; this.lines = lines; }
    }

    /** The details of the block at x, y, z, or null. */
    public Detail detailAt(int x, int y, int z) {
        if (details.isEmpty()) return null;
        if (detailIndex == null) {
            java.util.Map<Long, Detail> m = new java.util.HashMap<>();
            for (Detail d : details) m.put(((long) d.y << 40) ^ ((long) d.z << 20) ^ d.x, d);
            detailIndex = m;
        }
        return detailIndex.get(((long) y << 40) ^ ((long) z << 20) ^ x);
    }
    private java.util.Map<Long, Detail> detailIndex;

    /** The same build with another name / palette / cells, keeping the decorations and details. */
    public Blueprint with(String name, String[] palette, int[] cells) { return new Blueprint(name, sx, sy, sz, palette, cells, entities, details); }

    public int index(int x, int y, int z) { return (y * sz + z) * sx + x; }

    /** The block state at a local cell, or null for air / outside the grid. */
    public String stateAt(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) return null;
        int c = cells[index(x, y, z)];
        return c == 0 ? null : palette[c - 1];
    }

    /** True when layer y (0 = bottom) has at least one block - build files often have empty air layers at the bottom or top. */
    public boolean layerHasBlocks(int y) {
        if (y < 0 || y >= sy) return false;
        int from = y * sz * sx, to = from + sz * sx;
        for (int i = from; i < to; i++) if (cells[i] != 0) return true;
        return false;
    }

    public int blockCount() {
        int n = 0;
        for (int c : cells) if (c != 0) n++;
        return n;
    }

    /** Rotate clockwise (seen from above) by quarter turns, rotating block states too. */
    public Blueprint rotate(int turns) {
        int t = ((turns % 4) + 4) % 4;
        if (t == 0) return this;
        String[] pal = new String[palette.length];
        for (int i = 0; i < pal.length; i++) pal[i] = StateRotator.rotate(palette[i], t);
        int cx = sx, cz = sz;
        int[] cur = cells;
        for (int step = 0; step < t; step++) {
            int nx = cz, nz = cx; // dimensions swap each quarter turn
            int[] next = new int[cur.length];
            for (int y = 0; y < sy; y++)
                for (int z = 0; z < cz; z++)
                    for (int x = 0; x < cx; x++) {
                        int v = cur[(y * cz + z) * cx + x];
                        int px = cz - 1 - z, pz = x; // clockwise
                        next[(y * nz + pz) * nx + px] = v;
                    }
            cur = next; cx = nx; cz = nz;
        }
        java.util.List<Ent> ents = new java.util.ArrayList<>();
        for (Ent e : entities) {
            double ex = e.x, ez = e.z; int w = sx, d = sz;
            for (int step = 0; step < t; step++) { double nx = d - ez, nz = ex; ex = nx; ez = nz; int tmp = w; w = d; d = tmp; }
            ents.add(new Ent(e.type, ex, e.y, ez, e.yaw + 90f * t, e.item));
        }
        java.util.List<Detail> dets = new java.util.ArrayList<>();
        for (Detail d : details) {
            int dx = d.x, dz = d.z, w = sx, dd = sz;
            for (int step = 0; step < t; step++) { int nx = dd - 1 - dz, nz = dx; dx = nx; dz = nz; int tmp = w; w = dd; dd = tmp; }
            dets.add(new Detail(dx, d.y, dz, d.kind, d.lines));
        }
        return new Blueprint(name, cx, sy, cz, pal, cur, ents, dets);
    }

    /** Mirror image, flipped east <-> west. */
    public Blueprint mirrorX() {
        String[] pal = new String[palette.length];
        for (int i = 0; i < pal.length; i++) pal[i] = StateMirror.mirror(palette[i]);
        int[] out = new int[cells.length];
        for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++)
            out[index(sx - 1 - x, y, z)] = cells[index(x, y, z)];
        java.util.List<Ent> ents = new java.util.ArrayList<>();
        for (Ent e : entities) ents.add(new Ent(e.type, sx - e.x, e.y, e.z, -e.yaw, e.item));
        java.util.List<Detail> dets = new java.util.ArrayList<>();
        for (Detail d : details) dets.add(new Detail(sx - 1 - d.x, d.y, d.z, d.kind, d.lines));
        return new Blueprint(name, sx, sy, sz, pal, out, ents, dets);
    }

    /** A copy with every block whose state matches taken out (left empty). */
    public Blueprint without(java.util.function.Predicate<String> drop) {
        boolean[] d = new boolean[palette.length];
        for (int i = 0; i < d.length; i++) d[i] = drop.test(palette[i]);
        int[] out = cells.clone();
        for (int k = 0; k < out.length; k++) if (out[k] != 0 && d[out[k] - 1]) out[k] = 0;
        return new Blueprint(name, sx, sy, sz, palette, out, entities, details);
    }

    /** What the player must hold: item id -> count (air, fluids and second halves excluded). */
    public Map<String, Integer> materials() {
        int[] perPalette = new int[palette.length];
        for (int c : cells) if (c != 0) perPalette[c - 1]++;
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < palette.length; i++) {
            if (perPalette[i] == 0) continue;
            MaterialMap.Req r = MaterialMap.of(palette[i]);
            if (r != null) out.merge(r.itemId(), r.count() * perPalette[i], Integer::sum);
        }
        for (Ent e : entities) {   // item frames, paintings, armor stands, and what the frames hold
            out.merge(e.itemId(), 1, Integer::sum);
            if (e.item != null) out.merge(e.item, 1, Integer::sum);
        }
        return out;
    }
}
