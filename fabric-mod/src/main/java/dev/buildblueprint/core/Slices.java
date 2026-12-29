package dev.buildblueprint.core;

import java.util.ArrayList;
import java.util.List;

/** Cutting and repeating parts of a build: a new build made of chosen slices of another one, in any order. */
public final class Slices {
    private Slices() {}

    public static final int X = 0, Y = 1, Z = 2;
    public static int length(Blueprint bp, int axis) { return axis == X ? bp.sx : axis == Y ? bp.sy : bp.sz; }

    /** Only slices from..to (both included). */
    public static int[] keep(int from, int to) { int[] o = new int[to - from + 1]; for (int i = 0; i < o.length; i++) o[i] = from + i; return o; }
    /** Everything but slices from..to. */
    public static int[] cut(int n, int from, int to) { int[] o = new int[n - (to - from + 1)]; int k = 0; for (int i = 0; i < n; i++) if (i < from || i > to) o[k++] = i; return o; }
    /** Slices from..to again, `times` more times, right after themselves. */
    public static int[] repeat(int n, int from, int to, int times) {
        int len = to - from + 1; int[] o = new int[n + len * times]; int k = 0;
        for (int i = 0; i <= to; i++) o[k++] = i;
        for (int t = 0; t < times; t++) for (int i = from; i <= to; i++) o[k++] = i;
        for (int i = to + 1; i < n; i++) o[k++] = i;
        return o;
    }

    /** The build made of these slices along the axis. */
    public static Blueprint take(Blueprint bp, int axis, int[] order) {
        int n = order.length, sx = axis == X ? n : bp.sx, sy = axis == Y ? n : bp.sy, sz = axis == Z ? n : bp.sz;
        int[] cells = new int[sx * sy * sz];
        for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++)
            cells[(y * sz + z) * sx + x] = bp.cells[bp.index(axis == X ? order[x] : x, axis == Y ? order[y] : y, axis == Z ? order[z] : z)];
        List<Blueprint.Ent> ents = new ArrayList<>();
        List<Blueprint.Detail> dets = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int from = order[i], move = i - from;
            for (Blueprint.Ent e : bp.entities) {
                double at = axis == X ? e.x : axis == Y ? e.y : e.z;
                int slice = Math.max(0, Math.min(length(bp, axis) - 1, (int) Math.floor(at)));
                if (slice == from) ents.add(new Blueprint.Ent(e.type, e.x + (axis == X ? move : 0), e.y + (axis == Y ? move : 0), e.z + (axis == Z ? move : 0), e.yaw, e.item));
            }
            for (Blueprint.Detail d : bp.details)
                if ((axis == X ? d.x : axis == Y ? d.y : d.z) == from) dets.add(new Blueprint.Detail(d.x + (axis == X ? move : 0), d.y + (axis == Y ? move : 0), d.z + (axis == Z ? move : 0), d.kind, d.lines));
        }
        return new Blueprint(bp.name, sx, sy, sz, bp.palette, cells, ents, dets);
    }

    /** For a picture: the slices outside from..to in one plain grey block, so the picked part stands out. */
    public static Blueprint highlight(Blueprint bp, int axis, int from, int to, String grey) {
        String[] pal = java.util.Arrays.copyOf(bp.palette, bp.palette.length + 1);
        pal[pal.length - 1] = grey;
        int[] cells = bp.cells.clone();
        for (int y = 0; y < bp.sy; y++) for (int z = 0; z < bp.sz; z++) for (int x = 0; x < bp.sx; x++) {
            int at = axis == X ? x : axis == Y ? y : z, i = bp.index(x, y, z);
            if (cells[i] != 0 && (at < from || at > to)) cells[i] = pal.length;
        }
        return bp.with(bp.name, pal, cells);
    }
}
