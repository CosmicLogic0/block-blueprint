package dev.buildblueprint.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the extra data a block keeps in a schematic (its block entity): what a sign says, what a chest / barrel /
 * shulker box / hopper holds and the pattern on a banner. Works with the old and new ways Minecraft saves them.
 */
public final class BlockDetails {
    private BlockDetails() {}

    private static final String[] COLORS = {"white", "orange", "magenta", "light blue", "yellow", "lime", "pink", "gray",
            "light gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};

    /** Old two-letter banner pattern codes (before 1.20.5) and their names. */
    private static final Map<String, String> PATTERNS = new LinkedHashMap<>();
    static {
        String[] p = {"bs", "base", "ls", "stripe_left", "rs", "stripe_right", "ts", "stripe_top", "ms", "stripe_middle",
            "cs", "stripe_center", "dls", "stripe_downleft", "drs", "stripe_downright", "ss", "small_stripes", "cr", "cross",
            "sc", "straight_cross", "bl", "square_bottom_left", "br", "square_bottom_right", "tl", "square_top_left",
            "tr", "square_top_right", "bt", "triangle_bottom", "tt", "triangle_top", "bts", "triangles_bottom",
            "tts", "triangles_top", "ld", "diagonal_left", "rd", "diagonal_up_right", "lud", "diagonal_up_left",
            "rud", "diagonal_right", "mc", "circle", "mr", "rhombus", "vh", "half_vertical", "hh", "half_horizontal",
            "vhr", "half_vertical_right", "hhb", "half_horizontal_bottom", "bo", "border", "cbo", "curly_border",
            "gra", "gradient", "gru", "gradient_up", "bri", "bricks", "glb", "globe", "cre", "creeper", "sku", "skull",
            "flo", "flower", "moj", "mojang", "pig", "piglin", "flw", "flow", "gus", "guster"};
        for (int i = 0; i < p.length; i += 2) PATTERNS.put(p[i], p[i + 1]);
    }

    /** The block's details, or null when it has nothing worth showing (an empty sign or chest, a plain banner). */
    @SuppressWarnings("unchecked")
    public static Blueprint.Detail read(Map<String, Object> d, int x, int y, int z) {
        if (d == null) return null;
        // signs: 1.20+ keeps front_text / back_text, older ones Text1..Text4
        if (d.get("front_text") instanceof Map || d.get("Text1") != null) {
            List<String> lines = new ArrayList<>();
            if (d.get("front_text") instanceof Map) {
                lines.addAll(messages((Map<String, Object>) d.get("front_text")));
                if (d.get("back_text") instanceof Map) {
                    List<String> back = messages((Map<String, Object>) d.get("back_text"));
                    if (!allEmpty(back)) { while (lines.size() < 4) lines.add(""); lines.addAll(back); }
                }
            } else for (int i = 1; i <= 4; i++) lines.add(text(d.get("Text" + i)));
            if (allEmpty(lines)) return null;
            return new Blueprint.Detail(x, y, z, Blueprint.Detail.SIGN, lines.toArray(new String[0]));
        }
        if (d.get("Items") instanceof List) {
            Map<String, Integer> sum = new LinkedHashMap<>();
            for (Object o : (List<Object>) d.get("Items")) if (o instanceof Map) {
                Map<String, Object> it = (Map<String, Object>) o;
                if (!(it.get("id") instanceof String)) continue;
                String id = (String) it.get("id");
                if (id.indexOf(':') < 0) id = "minecraft:" + id;
                Object c = it.get("count") != null ? it.get("count") : it.get("Count");
                int n = c instanceof Number ? ((Number) c).intValue() : 1;
                if (n > 0 && !id.equals("minecraft:air")) sum.merge(id, n, Integer::sum);
            }
            if (sum.isEmpty()) return null;
            List<String> lines = new ArrayList<>();
            for (Map.Entry<String, Integer> e : sum.entrySet()) lines.add(e.getValue() + " " + e.getKey());
            return new Blueprint.Detail(x, y, z, Blueprint.Detail.ITEMS, lines.toArray(new String[0]));
        }
        Object pats = d.get("patterns") != null ? d.get("patterns") : d.get("Patterns");
        if (pats instanceof List && !((List<Object>) pats).isEmpty()) {
            List<String> lines = new ArrayList<>();
            for (Object o : (List<Object>) pats) if (o instanceof Map) {
                Map<String, Object> p = (Map<String, Object>) o;
                Object pat = p.get("pattern") != null ? p.get("pattern") : p.get("Pattern");
                Object col = p.get("color") != null ? p.get("color") : p.get("Color");
                String name = pat instanceof String ? (String) pat : pat instanceof Map && ((Map<String, Object>) pat).get("asset_id") instanceof String ? (String) ((Map<String, Object>) pat).get("asset_id") : "?";
                if (name.indexOf(':') >= 0) name = name.substring(name.indexOf(':') + 1);
                if (PATTERNS.containsKey(name)) name = PATTERNS.get(name);
                if (name.indexOf('/') >= 0) name = name.substring(name.lastIndexOf('/') + 1);
                String color = col instanceof Number ? COLORS[Math.floorMod(((Number) col).intValue(), 16)] : col instanceof String ? ((String) col).replace('_', ' ') : "";
                lines.add((color + " " + name.replace('_', ' ')).trim());
            }
            if (lines.isEmpty()) return null;
            return new Blueprint.Detail(x, y, z, Blueprint.Detail.BANNER, lines.toArray(new String[0]));
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<String> messages(Map<String, Object> side) {
        List<String> out = new ArrayList<>();
        if (side.get("messages") instanceof List) for (Object o : (List<Object>) side.get("messages")) out.add(text(o));
        while (out.size() < 4) out.add("");
        return out;
    }

    private static boolean allEmpty(List<String> l) {
        for (String s : l) if (!s.trim().isEmpty()) return false;
        return true;
    }

    /** Plain text from a sign line: a JSON text ("{"text":"Hi"}", "\"Hi\""), a text compound or plain text. */
    @SuppressWarnings("unchecked")
    public static String text(Object o) {
        if (o == null) return "";
        if (o instanceof Map) {
            Map<String, Object> m = (Map<String, Object>) o;
            StringBuilder sb = new StringBuilder();
            if (m.get("text") instanceof String) sb.append((String) m.get("text"));
            else if (m.get("translate") instanceof String) sb.append((String) m.get("translate"));
            if (m.get("extra") instanceof List) for (Object e : (List<Object>) m.get("extra")) sb.append(text(e));
            return sb.toString();
        }
        if (o instanceof List) { StringBuilder sb = new StringBuilder(); for (Object e : (List<Object>) o) sb.append(text(e)); return sb.toString(); }
        String s = o.toString().trim();
        if (s.isEmpty()) return "";
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) return unescape(s.substring(1, s.length() - 1));
        if (s.startsWith("{") || s.startsWith("[")) {   // JSON: join every "text" value
            StringBuilder sb = new StringBuilder();
            int i = 0;
            while ((i = s.indexOf("\"text\"", i)) >= 0) {
                int c = s.indexOf(':', i + 6);
                if (c < 0) break;
                int q = c + 1;
                while (q < s.length() && Character.isWhitespace(s.charAt(q))) q++;
                if (q >= s.length() || s.charAt(q) != '"') { i = c; continue; }
                StringBuilder v = new StringBuilder();
                int k = q + 1;
                for (; k < s.length(); k++) {
                    char ch = s.charAt(k);
                    if (ch == '\\' && k + 1 < s.length()) { v.append(ch).append(s.charAt(++k)); continue; }
                    if (ch == '"') break;
                    v.append(ch);
                }
                sb.append(unescape(v.toString()));
                i = k;
            }
            return sb.toString();
        }
        return s;
    }

    private static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\n", " ").replace("\\\\", "\\");
    }

    /** "12 minecraft:iron_ingot" -> {"minecraft:iron_ingot", "12"}. */
    public static String[] item(String line) {
        int sp = line.indexOf(' ');
        return sp < 0 ? new String[]{line, "1"} : new String[]{line.substring(sp + 1), line.substring(0, sp)};
    }

    /** "minecraft:iron_ingot" -> "Iron Ingot". */
    public static String nice(String id) {
        String p = id.indexOf(':') >= 0 ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();
        for (String w : p.split("_")) if (!w.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return sb.toString();
    }

    /** One short line for the action bar. */
    public static String summary(Blueprint.Detail d) {
        StringBuilder sb = new StringBuilder();
        if (d.kind.equals(Blueprint.Detail.SIGN)) {
            sb.append("Sign: ");
            boolean first = true;
            for (int i = 0; i < d.lines.length; i++) {
                if (i == 4) sb.append("  |  back: ");
                String l = d.lines[i].trim();
                if (l.isEmpty()) continue;
                if (!first && i != 4) sb.append(" / ");
                sb.append(l); first = false;
            }
        } else if (d.kind.equals(Blueprint.Detail.ITEMS)) {
            sb.append("Put in: ");
            for (int i = 0; i < d.lines.length && i < 5; i++) {
                String[] it = item(d.lines[i]);
                if (i > 0) sb.append(", ");
                sb.append(it[1]).append(' ').append(nice(it[0]));
            }
            if (d.lines.length > 5) sb.append(", +").append(d.lines.length - 5).append(" more");
        } else {
            sb.append("Banner: ");
            for (int i = 0; i < d.lines.length; i++) sb.append(i > 0 ? ", " : "").append(d.lines[i]);
        }
        String s = sb.toString();
        return s.length() > 160 ? s.substring(0, 157) + "..." : s;
    }
}
