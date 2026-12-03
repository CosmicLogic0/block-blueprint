package dev.buildblueprint.core.sync;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The server part's likes on server builds and its weekly challenge (protocol version 2), kept in files next to the
 * gallery folder so they survive restarts:
 * <ul>
 * <li>likes.txt - one line per build file: "file|uuid,uuid,..."</li>
 * <li>challenges/2026-W49.txt - this week's leaderboard: "uuid|name|percent|finished at (ms, 0 = not yet)"</li>
 * <li>challenge.txt (optional, written by the server owner) - the gallery file to use as the challenge every week;
 *     without it the challenge goes through the server builds, a new one each week.</li>
 * </ul>
 * Plain Java (no Minecraft), called from the server thread only.
 */
public final class Social {
    private final Supplier<Path> gallery;
    private final Consumer<String> log;
    private Map<String, Set<String>> likes;                 // file -> uuids
    private String boardWeek;
    private final Map<String, String[]> board = new LinkedHashMap<>();   // uuid -> {name, percent, finished at}

    public Social(Supplier<Path> gallery, Consumer<String> log) { this.gallery = gallery; this.log = log; }

    private Path home() { Path g = gallery.get().toAbsolutePath(); return g.getParent() == null ? g : g.getParent(); }

    // ---------------------------------------------------------------- likes

    /** "file|count|1 when this player liked it", for the files in the gallery now. */
    public List<String> likes(List<String> galleryRows, UUID me) {
        loadLikes();
        List<String> out = new ArrayList<>();
        for (String row : galleryRows) {
            String f = row.substring(0, row.lastIndexOf('|'));
            Set<String> s = likes.get(f);
            out.add(f + "|" + (s == null ? 0 : s.size()) + "|" + (s != null && s.contains(me.toString()) ? 1 : 0));
        }
        return out;
    }

    /** Like it, or take the like back. */
    public void toggleLike(String file, UUID me) {
        loadLikes();
        Set<String> s = likes.computeIfAbsent(file, k -> new LinkedHashSet<>());
        if (!s.remove(me.toString())) s.add(me.toString());
        if (s.isEmpty()) likes.remove(file);
        StringBuilder sb = new StringBuilder("# Build Blueprint: who liked which server build (file|player ids)\n");
        for (Map.Entry<String, Set<String>> e : likes.entrySet()) sb.append(e.getKey()).append('|').append(String.join(",", e.getValue())).append('\n');
        write(home().resolve("likes.txt"), sb.toString());
    }

    private void loadLikes() {
        if (likes != null) return;
        likes = new LinkedHashMap<>();
        for (String l : read(home().resolve("likes.txt"))) {
            int bar = l.lastIndexOf('|');
            if (l.startsWith("#") || bar <= 0) continue;
            Set<String> s = new LinkedHashSet<>();
            for (String id : l.substring(bar + 1).split(",")) if (!id.trim().isEmpty()) s.add(id.trim());
            if (!s.isEmpty()) likes.put(l.substring(0, bar), s);
        }
    }

    // ---------------------------------------------------------------- weekly challenge

    /** This week, like "2026-W49" (weeks start on Monday, server time). */
    public String week() { return week(LocalDate.now()); }
    static String week(LocalDate d) { return d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + String.format("%02d", d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)); }

    /** This week's challenge build (a gallery file), or null when the gallery is empty. */
    public String challengeFile(List<String> galleryRows) {
        List<String> files = new ArrayList<>();
        for (String row : galleryRows) files.add(row.substring(0, row.lastIndexOf('|')));
        if (files.isEmpty()) return null;
        for (String l : read(home().resolve("challenge.txt"))) {   // the server owner picked one
            String f = l.trim();
            if (!f.isEmpty() && !f.startsWith("#") && files.contains(f)) return f;
        }
        LocalDate d = LocalDate.now();
        int n = d.get(IsoFields.WEEK_BASED_YEAR) * 53 + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        files.sort(Comparator.naturalOrder());
        return files.get(Math.floorMod(n * 7919, files.size()));
    }

    /**
     * A player's progress on this week's challenge build. Only the best counts. Returns true when they just finished it.
     */
    public boolean progress(UUID id, String name, int placed, int all) {
        loadBoard();
        int pct = (int) Math.max(0, Math.min(100, placed * 100L / all));
        String[] e = board.get(id.toString());
        boolean finished = false;
        if (e == null) { e = new String[]{name, "0", "0"}; board.put(id.toString(), e); }
        boolean changed = !name.equals(e[0]);
        e[0] = name;
        if (pct > Integer.parseInt(e[1])) { e[1] = String.valueOf(pct); changed = true; }
        if (pct >= 100 && "0".equals(e[2])) { e[2] = String.valueOf(System.currentTimeMillis()); finished = changed = true; }
        if (changed) saveBoard();
        return finished;
    }

    /** The top 10 as "name|percent|1 when finished"; mine gets {my place (0 = not on it), my percent}. */
    public List<String> board(UUID me, int[] mine) {
        loadBoard();
        List<Map.Entry<String, String[]>> all = new ArrayList<>(board.entrySet());
        all.sort((a, b) -> {
            long fa = Long.parseLong(a.getValue()[2]), fb = Long.parseLong(b.getValue()[2]);
            if ((fa > 0) != (fb > 0)) return fa > 0 ? -1 : 1;           // finished first
            if (fa > 0) return Long.compare(fa, fb);                      // the earlier, the better
            return Integer.compare(Integer.parseInt(b.getValue()[1]), Integer.parseInt(a.getValue()[1]));
        });
        List<String> out = new ArrayList<>();
        mine[0] = 0; mine[1] = 0;
        for (int i = 0; i < all.size(); i++) {
            String[] v = all.get(i).getValue();
            if (all.get(i).getKey().equals(me.toString())) { mine[0] = i + 1; mine[1] = Integer.parseInt(v[1]); }
            if (i < 10) out.add(v[0] + "|" + v[1] + "|" + ("0".equals(v[2]) ? 0 : 1));
        }
        return out;
    }

    private void loadBoard() {
        String w = week();
        if (w.equals(boardWeek)) return;
        boardWeek = w;
        board.clear();
        for (String l : read(home().resolve("challenges").resolve(w + ".txt"))) {
            String[] p = l.split("\\|");
            if (l.startsWith("#") || p.length < 4) continue;
            try { Integer.parseInt(p[2]); Long.parseLong(p[3]); board.put(p[0], new String[]{p[1], p[2], p[3]}); } catch (NumberFormatException ignored) {}
        }
    }

    private void saveBoard() {
        StringBuilder sb = new StringBuilder("# Build Blueprint weekly challenge " + boardWeek + ": player id|name|percent|finished at (ms)\n");
        for (Map.Entry<String, String[]> e : board.entrySet()) sb.append(e.getKey()).append('|').append(e.getValue()[0]).append('|').append(e.getValue()[1]).append('|').append(e.getValue()[2]).append('\n');
        write(home().resolve("challenges").resolve(boardWeek + ".txt"), sb.toString());
    }

    /** "Spawn_castle.schem" -> "Spawn castle" (for messages). */
    public static String pretty(String file) {
        String n = file.contains(".") ? file.substring(0, file.lastIndexOf('.')) : file;
        return n.replace('_', ' ').trim();
    }

    private List<String> read(Path p) {
        try { return Files.exists(p) ? Files.readAllLines(p, StandardCharsets.UTF_8) : new ArrayList<>(); }
        catch (Exception e) { log.accept("couldn't read " + p + ": " + e); return new ArrayList<>(); }
    }
    private void write(Path p, String text) {
        try { Files.createDirectories(p.getParent()); Files.write(p, text.getBytes(StandardCharsets.UTF_8)); }
        catch (Exception e) { log.accept("couldn't write " + p + ": " + e); }
    }
}
