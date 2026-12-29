package dev.buildblueprint.client;

import dev.buildblueprint.core.Diary;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Keeps your building diary: blocks you placed in your builds, time spent building and builds finished, per day, in all
 * worlds together. Saved on this computer only (config/buildblueprint/diary.txt), never sent anywhere. Auto-build
 * doesn't count.
 */
public final class BuildDiary {
    private BuildDiary() {}

    private static Diary diary;
    private static boolean changed;
    private static long savedAt;

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("diary.txt"); }
    public static long today() { return LocalDate.now().toEpochDay(); }

    public static Diary get() {
        if (diary == null) {
            List<String> l = new ArrayList<>();
            try { if (Files.exists(file())) l = Files.readAllLines(file(), StandardCharsets.UTF_8); } catch (Exception ignored) {}
            diary = Diary.read(l);
        }
        return diary;
    }

    /** A block of the build went in (called while counting the build, once for each new block). */
    static void placed(String item, int n) {
        if (AutoBuild.running()) return;
        Diary d = get();
        long t = today();
        int had = d.on(t), hit = d.placed(t, item, n);
        changed = true;
        if (hit > 0) Chat.ok("You have placed " + hit + " blocks with Build Blueprint!");
        int goal = Settings.dayGoal;
        if (goal > 0 && had < goal && had + n >= goal) Chat.ok("Goal for today reached: " + goal + " blocks!");
    }
    static void time(long ms) { if (ms > 0 && ms < 10_000 && !AutoBuild.running()) { get().time(today(), ms); changed = true; } }
    static void finished(String name, int blocks, long ms) {
        int hit = get().finished(today(), name, blocks, ms);
        changed = true; save();
        if (hit > 1) Chat.ok("That is build number " + hit + " finished!");
    }

    /** Called now and then: writes the diary at most every 20 seconds. */
    static void tick() { if (changed && System.currentTimeMillis() - savedAt > 20_000) save(); }
    static void save() {
        if (diary == null || !changed) return;
        changed = false; savedAt = System.currentTimeMillis();
        try {   // first a new file, then swap: a crash halfway never loses the diary
            Files.createDirectories(file().getParent());
            Path tmp = file().resolveSibling("diary.tmp");
            Files.write(tmp, diary.write().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {}
    }
    /** For the automatic test only: a made-up diary (not saved). */
    static void demo(Diary d) { diary = d; changed = false; }
    static void forgetDemo() { diary = null; changed = false; }
}
