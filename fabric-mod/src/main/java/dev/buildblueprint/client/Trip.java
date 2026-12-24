package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.MaterialMap;
import dev.buildblueprint.core.Session;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/**
 * Trip planner: how far up what you carry gets you ("enough for layers 1 to 6"), and what to pack for the next layers.
 * Layers count from the lowest one that isn't finished; layers in between that are done are skipped.
 */
public final class Trip {
    private Trip() {}

    /** What's still to place on each layer, lowest first: {layer, item -> count}. Finished layers are left out. */
    private static List<Object[]> todo() {
        List<Object[]> out = new ArrayList<>();
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return out;
        Blueprint bp = s.blueprint();
        if (Materials.statusLength() != bp.sx * bp.sy * bp.sz) return out;
        MaterialMap.Req[] req = new MaterialMap.Req[bp.palette.length + 1];
        for (int i = 1; i < req.length; i++) req[i] = bp.palette[i - 1] == null ? null : MaterialMap.of(bp.palette[i - 1]);
        for (int y = 0; y < bp.sy; y++) {
            Map<String, Integer> need = new LinkedHashMap<>();
            for (int i = bp.index(0, y, 0), end = i + bp.sx * bp.sz; i < end; i++) {
                byte st = Materials.statusAt(i);
                if (bp.cells[i] == 0 || (st != 1 && st != 3)) continue;
                MaterialMap.Req r = req[bp.cells[i]];
                if (r != null) need.merge(r.itemId(), r.count(), Integer::sum);
            }
            if (!need.isEmpty()) out.add(new Object[]{y, need});
        }
        return out;
    }

    private static List<Object[]> cache = new ArrayList<>();
    private static long at;
    private static Blueprint of;
    /** Worked out at most every 2 seconds: a big build takes a moment. */
    private static List<Object[]> now() {
        Blueprint bp = BuildBlueprintClient.SESSION.blueprint();
        if (bp != of || System.currentTimeMillis() - at > 2000) { cache = todo(); of = bp; at = System.currentTimeMillis(); }
        return cache;
    }

    /** {first, last} layer (from 0) you carry every block for, or null when you can't finish even the first. */
    @SuppressWarnings("unchecked")
    static int[] covers() {
        Map<String, Integer> have = PlayerInfo.carried(), used = new LinkedHashMap<>();
        int first = -1, last = -1;
        for (Object[] l : now()) {
            boolean ok = true;
            for (Map.Entry<String, Integer> e : ((Map<String, Integer>) l[1]).entrySet())
                if (used.merge(e.getKey(), e.getValue(), Integer::sum) > have.getOrDefault(e.getKey(), 0)) ok = false;
            if (!ok) break;
            if (first < 0) first = (Integer) l[0];
            last = (Integer) l[0];
        }
        return first < 0 ? null : new int[]{first, last};
    }

    /** One line: how far what you carry gets you. Empty when there's nothing to say. */
    static String line() {
        List<Object[]> t = now();
        if (t.isEmpty()) return "";
        int[] c = covers();
        if (c == null) return "Not enough on you to finish layer " + ((Integer) t.get(0)[0] + 1) + " yet";
        if (c[1] == (Integer) t.get(t.size() - 1)[0]) return "You carry enough to finish the build";
        return c[0] == c[1] ? "You carry enough for layer " + (c[0] + 1) : "You carry enough for layers " + (c[0] + 1) + " to " + (c[1] + 1);
    }

    /** Which layers "the next n" are, like "Layers 4 to 8". */
    static String name(int n) {
        List<Object[]> t = now();
        if (t.isEmpty()) return "Next layers";
        int a = (Integer) t.get(0)[0] + 1, b = (Integer) t.get(Math.min(n, t.size()) - 1)[0] + 1;
        return a == b ? "Layer " + a : "Layers " + a + " to " + b;
    }

    /** The blocks for the next n unfinished layers together. */
    @SuppressWarnings("unchecked")
    static List<Materials.Row> rows(int n) {
        Map<String, Integer> sum = new LinkedHashMap<>(), have = PlayerInfo.carried();
        List<Object[]> t = now();
        for (int i = 0; i < Math.min(n, t.size()); i++) for (Map.Entry<String, Integer> e : ((Map<String, Integer>) t.get(i)[1]).entrySet()) sum.merge(e.getKey(), e.getValue(), Integer::sum);
        List<Materials.Row> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : sum.entrySet()) {
            ItemStack icon = Materials.stackFor(e.getKey());
            out.add(new Materials.Row(e.getKey(), icon, icon.isEmpty() ? PlayerInfo.pretty(e.getKey()) : icon.getHoverName().getString(), e.getValue(), e.getValue(), have.getOrDefault(e.getKey(), 0)));
        }
        return out;
    }
}
