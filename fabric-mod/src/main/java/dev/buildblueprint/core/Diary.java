package dev.buildblueprint.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Everything you built with the mod, over time: blocks and minutes per day, blocks by kind, and the builds you finished. Pure data. */
public final class Diary {
    /** One day (days since 1970): blocks placed and time spent building. */
    public static final class Day { public int blocks; public long ms; }
    public static final class Done {
        public final String name; public final int blocks; public final long ms, day;
        public Done(String name, int blocks, long ms, long day) { this.name = name; this.blocks = blocks; this.ms = ms; this.day = day; }
    }

    public final TreeMap<Long, Day> days = new TreeMap<>();
    public final Map<String, Integer> kinds = new LinkedHashMap<>();
    public final List<Done> done = new ArrayList<>();
    private static final int KEEP_DONE = 500, KEEP_KINDS = 400;

    public static final int[] BLOCK_GOALS = {100, 500, 1_000, 5_000, 10_000, 25_000, 50_000, 100_000, 250_000, 500_000, 1_000_000};
    public static final int[] BUILD_GOALS = {1, 5, 10, 25, 50, 100, 250};

    private Day day(long d) { return days.computeIfAbsent(d, (Long k) -> new Day()); }

    /** Blocks placed. Returns the milestone this passes, or 0. */
    public int placed(long d, String item, int n) {
        long before = blocks();
        day(d).blocks += n;
        kinds.merge(item, n, Integer::sum);
        return passed(BLOCK_GOALS, before, before + n);
    }
    public void time(long d, long ms) { day(d).ms += ms; }
    /** A finished build. Returns the milestone this passes (5th build, 10th...), or 0. */
    public int finished(long d, String name, int blocks, long ms) {
        int before = done.size();
        done.add(0, new Done(name == null ? "Build" : name.replace('\t', ' ').replace('\n', ' '), blocks, ms, d));
        while (done.size() > KEEP_DONE) done.remove(done.size() - 1);
        return passed(BUILD_GOALS, before, before + 1);
    }
    private static int passed(int[] goals, long before, long after) { int hit = 0; for (int g : goals) if (before < g && after >= g) hit = g; return hit; }

    public long blocks() { long n = 0; for (Day d : days.values()) n += d.blocks; return n; }
    public long ms() { long n = 0; for (Day d : days.values()) n += d.ms; return n; }
    public int on(long d) { Day x = days.get(d); return x == null ? 0 : x.blocks; }
    /** The day with the most blocks, or -1. */
    public long bestDay() { long best = -1; int n = 0; for (Map.Entry<Long, Day> e : days.entrySet()) if (e.getValue().blocks > n) { n = e.getValue().blocks; best = e.getKey(); } return best; }

    /** How many days in a row you built, up to today (or yesterday, when you haven't built today yet). */
    public int streak(long today) {
        long d = on(today) > 0 ? today : today - 1; int n = 0;
        while (on(d) > 0) { n++; d--; }
        return n;
    }
    public int longestStreak() {
        int best = 0, n = 0; long last = Long.MIN_VALUE;
        for (Map.Entry<Long, Day> e : days.entrySet()) { if (e.getValue().blocks <= 0) continue; n = e.getKey() == last + 1 ? n + 1 : 1; last = e.getKey(); best = Math.max(best, n); }
        return best;
    }
    /** The next block milestone still ahead, or 0 after the last one. */
    public int nextGoal() { long n = blocks(); for (int g : BLOCK_GOALS) if (n < g) return g; return 0; }
    /** The blocks you placed most: item -> how many, the most first. */
    public List<Map.Entry<String, Integer>> top(int n) {
        List<Map.Entry<String, Integer>> l = new ArrayList<>(kinds.entrySet());
        l.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return l.size() > n ? new ArrayList<>(l.subList(0, n)) : l;
    }

    // ---- as text: one line each, starting with what it is
    public String write() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Long, Day> e : days.entrySet()) sb.append("day\t").append(e.getKey()).append('\t').append(e.getValue().blocks).append('\t').append(e.getValue().ms).append('\n');
        for (Map.Entry<String, Integer> e : top(KEEP_KINDS)) sb.append("kind\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        for (Done d : done) sb.append("done\t").append(d.day).append('\t').append(d.blocks).append('\t').append(d.ms).append('\t').append(d.name).append('\n');
        return sb.toString();
    }
    public static Diary read(List<String> lines) {
        Diary d = new Diary();
        for (String l : lines) {
            String[] p = l.split("\t", 5);
            try {
                if (p[0].equals("day") && p.length >= 4) { Day x = d.day(Long.parseLong(p[1])); x.blocks = Integer.parseInt(p[2]); x.ms = Long.parseLong(p[3]); }
                else if (p[0].equals("kind") && p.length >= 3) d.kinds.put(p[1], Integer.parseInt(p[2]));
                else if (p[0].equals("done") && p.length >= 5) d.done.add(new Done(p[4], Integer.parseInt(p[2]), Long.parseLong(p[3]), Long.parseLong(p[1])));
            } catch (NumberFormatException ignored) {}   // a damaged line: leave it out
        }
        return d;
    }
}
