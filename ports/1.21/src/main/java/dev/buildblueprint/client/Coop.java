package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;

/**
 * Co-op: friends build the same blueprint together. Everyone loads it at the same spot (the co-op code has the exact
 * position), picks how many builders there are and which one they are, and then only sees - and only counts - their own
 * part of the build. The build is cut side by side into equal strips along its longer side, or into floors (each with
 * about the same number of blocks), so nobody gets in anyone's way.
 * Roles (1.12.0): instead of a builder number, one player can be the gatherer: they see the whole build and its whole
 * shopping list, and fetch blocks for everyone.
 */
public final class Coop {
    private Coop() {}

    public static int parts = 1;   // 1 = off
    public static int me = 1;      // 1..parts, 0 = the gatherer
    public static int split = 0;   // 0 side by side (strips), 1 floors

    public static boolean on() { return parts > 1; }
    public static boolean gatherer() { return on() && me == 0; }
    public static void off() { parts = 1; me = 1; }
    public static void set(int p, int m) { parts = Math.max(1, Math.min(4, p)); me = m == 0 && parts > 1 ? 0 : Math.max(1, Math.min(parts, m)); }

    /** Is this cell (blueprint coordinates) in my part? */
    public static boolean mine(Blueprint bp, int x, int y, int z) {
        if (parts <= 1 || bp == null || me == 0) return true;
        if (split == 1) return floorOf(bp, y) == me - 1;
        boolean alongX = bp.sx >= bp.sz;
        int c = alongX ? x : z, size = alongX ? bp.sx : bp.sz;
        return Math.min(parts - 1, c * parts / Math.max(1, size)) == me - 1;
    }

    // floors: where each builder's floors start, so every builder gets about the same number of blocks
    private static Blueprint floorsFor; private static int floorsParts; private static int[] floorOfLayer;
    private static int floorOf(Blueprint bp, int y) {
        if (bp != floorsFor || floorsParts != parts || floorOfLayer == null || floorOfLayer.length != bp.sy) {
            long[] per = new long[bp.sy]; long all = 0;
            for (int yy = 0; yy < bp.sy; yy++) for (int z = 0; z < bp.sz; z++) for (int x = 0; x < bp.sx; x++) if (bp.cells[bp.index(x, yy, z)] != 0) { per[yy]++; all++; }
            int[] f = new int[bp.sy]; long run = 0;
            for (int yy = 0; yy < bp.sy; yy++) {   // a layer goes to the builder whose share its middle falls in
                long mid = run + per[yy] / 2;
                f[yy] = all == 0 ? Math.min(parts - 1, yy * parts / Math.max(1, bp.sy)) : (int) Math.min(parts - 1, mid * parts / all);
                run += per[yy];
            }
            floorOfLayer = f; floorsFor = bp; floorsParts = parts;
        }
        return y < 0 || y >= floorOfLayer.length ? -1 : floorOfLayer[y];
    }

    /** "part 1 of 2 (the west end)" style description of my part. */
    public static String where(Blueprint bp) {
        if (!on() || bp == null) return "";
        if (me == 0) return Tr.t("the gatherer - everyone's blocks");
        if (split == 1) {
            int lo = -1, hi = -1;
            for (int y = 0; y < bp.sy; y++) if (floorOf(bp, y) == me - 1) { if (lo < 0) lo = y; hi = y; }
            String fl = lo < 0 ? "no layers" : lo == hi ? "layer " + (lo + 1) : "layers " + (lo + 1) + "-" + (hi + 1);
            return "part " + me + " of " + parts + " (" + Tr.t(fl) + ")";
        }
        boolean alongX = bp.sx >= bp.sz;
        String side = me == 1 ? (alongX ? "the west end" : "the north end") : me == parts ? (alongX ? "the east end" : "the south end") : "the middle";
        return "part " + me + " of " + parts + " (" + Tr.t(side) + ")";
    }
}
