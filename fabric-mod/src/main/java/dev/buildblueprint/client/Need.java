package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.MaterialMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What a build needs before it's loaded: its blocks, and how much of that you already have (carried or in chests near you). */
public final class Need {
    private Need() {}

    /** One kind of block of a build. */
    public static final class Row {
        public final String id; public final int need, have;
        Row(String id, int need, int have) { this.id = id; this.need = need; this.have = have; }
    }

    /** Item id -> how many the whole build takes. */
    public static Map<String, Integer> of(Blueprint bp) {
        int[] n = new int[bp.palette.length + 1];
        for (int c : bp.cells) if (c > 0) n[c]++;
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 1; i < n.length; i++) {
            if (n[i] == 0 || bp.palette[i - 1] == null) continue;
            MaterialMap.Req r = MaterialMap.of(bp.palette[i - 1]);
            if (r != null) out.merge(r.itemId(), n[i] * r.count(), Integer::sum);
        }
        return out;
    }

    /** What you have to build with: carried, in your ender chest, and in the chests you've opened within 48 blocks. */
    public static Map<String, Integer> yours() {
        Map<String, Integer> out = PlayerInfo.inventoryCounts();
        for (Map.Entry<String, Integer> e : Chests.allNearby(48).entrySet()) out.merge(e.getKey(), e.getValue(), Integer::sum);
        return out;
    }

    public static List<Row> rows(Map<String, Integer> need, Map<String, Integer> have) {
        List<Row> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : need.entrySet()) out.add(new Row(e.getKey(), e.getValue(), have.getOrDefault(e.getKey(), 0)));
        out.sort((a, b) -> Integer.compare(Math.max(0, b.need - b.have), Math.max(0, a.need - a.have)) != 0 ? Integer.compare(Math.max(0, b.need - b.have), Math.max(0, a.need - a.have)) : Integer.compare(b.need, a.need));
        return out;
    }

    /** How much of the build you already have the blocks for, 0 to 100. */
    public static int percent(Map<String, Integer> need, Map<String, Integer> have) {
        long all = 0, got = 0;
        for (Map.Entry<String, Integer> e : need.entrySet()) { all += e.getValue(); got += Math.min(e.getValue(), have.getOrDefault(e.getKey(), 0)); }
        return all == 0 ? 0 : (int) (100 * got / all);
    }
}
