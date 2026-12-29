package dev.buildblueprint.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Which blocks belong together: every part of a wood (planks, logs, stairs, doors...), of a stone (block, stairs, slab,
 * wall) and everything of one color. Lets a whole wood, stone or color be changed at once, every part to its match.
 */
public final class Families {
    private Families() {}

    public static final int WOOD = 0, STONE = 1, COLOR = 2;
    public static final String[] KIND_NAMES = {"Wood", "Stone", "Color"};

    /** One family: its kind, the name players know, the block that stands for it in a list, and part name -> block (without "minecraft:"). */
    public static final class Family {
        public final int kind; public final String key, name, icon; public final Map<String, String> parts;
        Family(int kind, String key, String name, String icon, Map<String, String> parts) { this.kind = kind; this.key = key; this.name = name; this.icon = icon; this.parts = parts; }
        public String iconId() { return "minecraft:" + icon; }
    }

    private static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped"};
    private static final String[] WOOD_PARTS = {"planks", "stairs", "slab", "fence", "fence_gate", "door", "trapdoor", "button", "pressure_plate", "sign", "wall_sign",
            "hanging_sign", "wall_hanging_sign", "leaves", "sapling", "shelf"};
    private static final String[] COLORS = {"white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink"};
    private static final String[] COLOR_PARTS = {"wool", "carpet", "concrete", "concrete_powder", "terracotta", "glazed_terracotta", "stained_glass", "stained_glass_pane",
            "bed", "banner", "wall_banner", "candle", "shulker_box", "concrete_stairs", "concrete_slab", "wool_stairs", "wool_slab"};
    // name | block | start of the stairs / slab / wall names ("-" = the block has no such parts under that name)
    private static final String[][] STONES = {
            {"Stone", "stone", "stone"}, {"Smooth stone", "smooth_stone", "smooth_stone"}, {"Cobblestone", "cobblestone", "cobblestone"}, {"Mossy cobblestone", "mossy_cobblestone", "mossy_cobblestone"},
            {"Stone bricks", "stone_bricks", "stone_brick"}, {"Mossy stone bricks", "mossy_stone_bricks", "mossy_stone_brick"},
            {"Andesite", "andesite", "andesite"}, {"Polished andesite", "polished_andesite", "polished_andesite"}, {"Diorite", "diorite", "diorite"}, {"Polished diorite", "polished_diorite", "polished_diorite"},
            {"Granite", "granite", "granite"}, {"Polished granite", "polished_granite", "polished_granite"},
            {"Cobbled deepslate", "cobbled_deepslate", "cobbled_deepslate"}, {"Polished deepslate", "polished_deepslate", "polished_deepslate"},
            {"Deepslate bricks", "deepslate_bricks", "deepslate_brick"}, {"Deepslate tiles", "deepslate_tiles", "deepslate_tile"},
            {"Tuff", "tuff", "tuff"}, {"Polished tuff", "polished_tuff", "polished_tuff"}, {"Tuff bricks", "tuff_bricks", "tuff_brick"},
            {"Blackstone", "blackstone", "blackstone"}, {"Polished blackstone", "polished_blackstone", "polished_blackstone"}, {"Polished blackstone bricks", "polished_blackstone_bricks", "polished_blackstone_brick"},
            {"Bricks", "bricks", "brick"}, {"Mud bricks", "mud_bricks", "mud_brick"}, {"Resin bricks", "resin_bricks", "resin_brick"},
            {"Sandstone", "sandstone", "sandstone"}, {"Smooth sandstone", "smooth_sandstone", "smooth_sandstone"}, {"Red sandstone", "red_sandstone", "red_sandstone"}, {"Smooth red sandstone", "smooth_red_sandstone", "smooth_red_sandstone"},
            {"Nether bricks", "nether_bricks", "nether_brick"}, {"Red nether bricks", "red_nether_bricks", "red_nether_brick"}, {"End stone bricks", "end_stone_bricks", "end_stone_brick"},
            {"Prismarine", "prismarine", "prismarine"}, {"Prismarine bricks", "prismarine_bricks", "prismarine_brick"}, {"Dark prismarine", "dark_prismarine", "dark_prismarine"},
            {"Quartz", "quartz_block", "quartz"}, {"Smooth quartz", "smooth_quartz", "smooth_quartz"}, {"Purpur", "purpur_block", "purpur"},
            {"Cut copper", "cut_copper", "cut_copper"}, {"Waxed cut copper", "waxed_cut_copper", "waxed_cut_copper"}, {"Oxidized cut copper", "oxidized_cut_copper", "oxidized_cut_copper"}, {"Waxed oxidized cut copper", "waxed_oxidized_cut_copper", "waxed_oxidized_cut_copper"},
            {"Cinnabar", "cinnabar", "cinnabar"}, {"Cinnabar bricks", "cinnabar_bricks", "cinnabar_brick"}, {"Sulfur", "sulfur", "sulfur"}, {"Sulfur bricks", "sulfur_bricks", "sulfur_brick"},
    };

    public static final List<Family> ALL = new ArrayList<>();
    private static final Map<String, Object[]> OF = new HashMap<>();   // block id -> {Family, part}

    static {
        for (String w : WOODS) {
            boolean nether = w.equals("crimson") || w.equals("warped"), bamboo = w.equals("bamboo");
            Map<String, String> p = new LinkedHashMap<>();
            for (String part : WOOD_PARTS) if (!((nether || bamboo) && (part.equals("leaves") || part.equals("sapling")))) p.put(part, w + "_" + part);
            if (w.equals("mangrove")) p.put("sapling", "mangrove_propagule");
            if (p.containsKey("sapling")) p.put("potted_sapling", "potted_" + p.get("sapling"));
            p.put("log", bamboo ? "bamboo_block" : w + (nether ? "_stem" : "_log"));
            p.put("wood", bamboo ? "bamboo_block" : w + (nether ? "_hyphae" : "_wood"));
            p.put("stripped_log", bamboo ? "stripped_bamboo_block" : "stripped_" + w + (nether ? "_stem" : "_log"));
            p.put("stripped_wood", bamboo ? "stripped_bamboo_block" : "stripped_" + w + (nether ? "_hyphae" : "_wood"));
            add(new Family(WOOD, w, nice(w), w + "_planks", p));
        }
        for (String[] s : STONES) {
            Map<String, String> p = new LinkedHashMap<>();
            p.put("block", s[1]); p.put("stairs", s[2] + "_stairs"); p.put("slab", s[2] + "_slab"); p.put("wall", s[2] + "_wall");
            add(new Family(STONE, s[1], s[0], s[1], p));
        }
        for (String c : COLORS) {
            Map<String, String> p = new LinkedHashMap<>();
            for (String part : COLOR_PARTS) p.put(part, c + "_" + part);
            add(new Family(COLOR, c, nice(c), c + "_wool", p));
        }
    }
    private static void add(Family f) {
        ALL.add(f);
        for (Map.Entry<String, String> e : f.parts.entrySet()) OF.putIfAbsent("minecraft:" + e.getValue(), new Object[]{f, e.getKey()});
    }
    private static String nice(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.split("_")) { if (b.length() > 0) b.append(' '); b.append(b.length() == 0 ? Character.toUpperCase(w.charAt(0)) + w.substring(1) : w); }
        return b.toString();
    }

    /** The family a block belongs to, or null. */
    public static Family of(String blockId) { Object[] o = OF.get(blockId); return o == null ? null : (Family) o[0]; }

    /** The same part in another family of the same kind, if this Minecraft has it; else null. */
    public static String match(String blockId, Family to, Predicate<String> exists) {
        Object[] o = OF.get(blockId);
        if (o == null || ((Family) o[0]).kind != to.kind) return null;
        String part = (String) o[1], n = to.parts.get(part);
        if (n != null && exists.test("minecraft:" + n)) return "minecraft:" + n;
        return null;
    }

    /** The families these blocks belong to, with how many blocks of each: the biggest first. */
    public static List<Map.Entry<Family, Integer>> in(Map<String, Integer> counts, int kind) {
        Map<Family, Integer> m = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) { Family f = of(e.getKey()); if (f != null && f.kind == kind) m.merge(f, e.getValue(), Integer::sum); }
        List<Map.Entry<Family, Integer>> out = new ArrayList<>(m.entrySet());
        out.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return out;
    }

    /** What changes when these families (from) become `to`: old block -> new block. Blocks without a match are left out (see left). */
    public static Map<String, String> plan(Collection<String> blocks, Collection<Family> from, Family to, Predicate<String> exists) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String b : blocks) {
            Family f = of(b);
            if (f == null || f == to || !from.contains(f)) continue;
            String n = match(b, to, exists);
            if (n != null && !n.equals(b)) m.put(b, n);
        }
        return m;
    }
    /** The blocks of those families that have no match in `to` (they stay as they are). */
    public static List<String> left(Collection<String> blocks, Collection<Family> from, Family to, Predicate<String> exists) {
        List<String> out = new ArrayList<>();
        for (String b : blocks) { Family f = of(b); if (f != null && f != to && from.contains(f) && match(b, to, exists) == null) out.add(b); }
        return out;
    }
}
