package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Session;

/**
 * Layer-by-layer building. Home = next layer up, End = next layer down (past the top = show everything).
 * You can switch to any layer whenever you like. The mod only changes layer by itself when something
 * just happened: you finished the layer you're on (it moves to the next unfinished one), or a block in a
 * lower layer that was complete just got broken (it goes back there so you can fix it).
 */
public final class Layers {
    private Layers() {}

    private static int[] prev;              // blocks missing per layer at the last recount
    private static Blueprint prevBp;        // ...for this blueprint
    private static long prevPos = Long.MIN_VALUE;

    /** Lowest layer that still has blocks missing; before the first count, the lowest layer that has any blocks at all. */
    public static int firstUnfinished() {
        if (prev != null) for (int y = 0; y < prev.length; y++) if (prev[y] > 0) return y;
        Session s = BuildBlueprintClient.SESSION;
        if (s.loaded()) for (int y = 0; y < s.blueprint().sy; y++) if (s.blueprint().layerHasBlocks(y)) return y;
        return 0;
    }

    /** Shift+Home: straight to the lowest layer that still has blocks missing. */
    public static void jumpUnfinished() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return;
        int y = firstUnfinished();
        if (prev != null && (y >= prev.length || prev[y] == 0)) { Chat.bar("Every layer is finished"); return; }
        s.layer = y;
        Chat.bar("Layer " + (y + 1) + " of " + s.blueprint().sy + " still has " + (prev != null && y < prev.length ? prev[y] + " " : "") + "blocks missing");
    }

    /** The layer at the height you're standing. */
    public static void toFeet() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return;
        if (s.sliceAxis != 0) { sliceHere(s); say(s); return; }
        int y = Math.max(0, Math.min(s.blueprint().sy - 1, PlayerInfo.y() - s.oy));
        s.layer = y;
        Materials.refresh();
        Chat.bar("Layer " + (y + 1) + " of " + s.blueprint().sy + " - where you're standing");
    }

    private static final String[] VIEWS = {"One layer", "Up to here", "3 layers", "Side slice", "Front slice"};
    private static int view(Session s) { return s.sliceAxis == 1 ? 3 : s.sliceAxis == 2 ? 4 : s.layerMode; }
    public static String viewLabel() { return VIEWS[view(BuildBlueprintClient.SESSION)]; }

    /** The next way of looking at the build: one layer, all up to it, three layers, or slices from two sides. */
    public static void nextView() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return;
        int v = (view(s) + 1) % VIEWS.length;
        s.layerMode = v < 3 ? v : 0;
        s.sliceAxis = v == 3 ? 1 : v == 4 ? 2 : 0;
        if (s.sliceAxis != 0) sliceHere(s);
        else if (s.layer < 0) s.layer = firstUnfinished();
        Materials.refresh();
        say(s);
    }
    private static void sliceHere(Session s) { s.sliceAt = Math.max(0, Math.min(s.slices() - 1, s.sliceAxis == 1 ? PlayerInfo.x() - s.ox : PlayerInfo.z() - s.oz)); }
    private static void say(Session s) { Chat.bar(s.sliceAxis != 0 ? "Slice " + (s.sliceAt + 1) + " of " + s.slices() + "  ·  " + KeyNames.layerUp + " / " + KeyNames.layerDown + " = next slice" : s.viewName(s.layer)); }

    public static void step(int d) {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return;
        if (s.sliceAxis != 0) { s.sliceAt = Math.max(0, Math.min(s.slices() - 1, s.sliceAt + d)); Materials.refresh(); say(s); return; }
        int top = s.blueprint().sy - 1;
        if (s.layer < 0) s.layer = d > 0 ? 0 : top;
        else { s.layer += d; if (s.layer > top) s.layer = -1; else if (s.layer < 0) s.layer = 0; }
        // empty layers (air only) show nothing: step over them
        while (s.layer >= 0 && s.layer <= top && !s.blueprint().layerHasBlocks(s.layer)) {
            s.layer += d > 0 ? 1 : -1;
            if (s.layer > top) s.layer = -1;
            else if (s.layer < 0) { s.layer = -1; break; }
        }
        Chat.bar(s.layer < 0 ? "Showing all layers" : s.viewName(s.layer) + " of " + (top + 1));
    }

    /** Called after each recount with how many blocks are still missing on every layer. */
    static void auto(int[] left) {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || left == null) { prev = null; return; }
        long pos = ((long) s.ox * 31 + s.oy) * 31 + s.oz;
        // A different build, a rotation or a move: just remember the new counts, don't jump around.
        if (prev == null || prev.length != left.length || prevBp != s.blueprint() || prevPos != pos) {
            prev = left.clone(); prevBp = s.blueprint(); prevPos = pos;
            // first count after placing: if the layer shown has nothing left to place (an empty air layer, or already
            // built), go to the lowest layer that still needs blocks - otherwise the build looks invisible
            if (s.layer >= 0 && Settings.autoLayer && (s.layer >= left.length || left[s.layer] == 0))
                for (int y = 0; y < left.length; y++) if (left[y] > 0) { s.layer = y; break; }
            return;
        }
        int[] before = prev;
        prev = left.clone();
        if (s.layer < 0 || s.sliceAxis != 0 || !Settings.autoLayer) return;
        int cur = Math.min(s.layer, left.length - 1);
        // 1) a lower layer that was finished just lost a block -> go fix it
        for (int y = 0; y < cur; y++)
            if (before[y] == 0 && left[y] > 0) { s.layer = y; Chat.bar("A block in layer " + (y + 1) + " was broken - back to layer " + (y + 1)); return; }
        // 2) the layer you're on was just finished -> next unfinished layer above it (or any left below)
        if (before[cur] > 0 && left[cur] == 0) {
            int next = -1;
            for (int y = cur + 1; y < left.length; y++) if (left[y] > 0) { next = y; break; }
            if (next < 0) for (int y = 0; y < cur; y++) if (left[y] > 0) { next = y; break; }
            if (next < 0) { s.layer = -1; Chat.bar("Build complete!"); Chat.ding(true); return; }
            s.layer = next;
            Chat.bar("Layer " + (cur + 1) + " done! Now layer " + (next + 1));
            Chat.ding(false);
        }
    }
}
