package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Inside;
import dev.buildblueprint.core.MaterialMap;
import dev.buildblueprint.core.Session;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * "Space check": is there room for the build where it stands? Finds the world's blocks that have to go (where the build
 * has a block, or indoors), and the parts of the bottom that hang in the air. Can box them in the world, and find the
 * height with the least digging and filling.
 */
public final class SpaceCheck {
    private SpaceCheck() {}

    /** What was found: block id -> how many to dig, bottom blocks with nothing under them, and the deepest gap. */
    public static final class Result {
        public final Map<String, Integer> dig = new LinkedHashMap<>();
        public int digTotal, gaps, bottom, deepest, unseen;
        public final List<BlockPos> spots = new ArrayList<>();   // the nearest ones to dig (for the boxes)
        public boolean clear() { return digTotal == 0 && gaps == 0; }
    }

    private static final int MAX_BOXES = 400;
    static final int MAX_CELLS = 4_000_000;     // bigger builds: too much to look through at once
    private static final int REACH = 8;         // "Best height" looks this far up and down
    public static boolean showing = false;
    private static List<AABB> boxes = Collections.emptyList();
    private static long nextLook = 0;

    private static Blueprint insideOf; private static boolean[] inside;
    private static boolean[] inside(Blueprint bp) { if (insideOf != bp) { inside = Inside.of(bp); insideOf = bp; } return inside; }

    private static boolean solid(BlockState b) { return !b.isAir() && !b.canBeReplaced(); }
    private static boolean wet(BlockState b) { return !b.getFluidState().isEmpty(); }

    /** The lowest layer that has blocks. */
    private static int bottomLayer(Blueprint bp) { for (int y = 0; y < bp.sy; y++) if (bp.layerHasBlocks(y)) return y; return 0; }

    public static boolean tooBig() { Session s = BuildBlueprintClient.SESSION; return s.loaded() && s.blueprint().cells.length > MAX_CELLS; }

    /** Looks at the build where it is now. Null when there's no build (or it's too big). */
    public static Result check() {
        Session s = BuildBlueprintClient.SESSION;
        Minecraft mc = Minecraft.getInstance();
        if (!s.loaded() || mc.level == null || mc.player == null || tooBig()) return null;
        Blueprint bp = s.blueprint();
        boolean[] in = inside(bp);
        Result r = new Result();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Map<String, Integer> dig = new LinkedHashMap<>();
        List<long[]> found = new ArrayList<>();
        for (int y = 0; y < bp.sy; y++) for (int z = 0; z < bp.sz; z++) for (int x = 0; x < bp.sx; x++) {
            int i = bp.index(x, y, z), c = bp.cells[i];
            if (c == 0 && !in[i]) continue;
            int wx = s.ox + x, wy = s.oy + y, wz = s.oz + z;
            if (!mc.level.getChunkSource().hasChunk(wx >> 4, wz >> 4)) { r.unseen++; continue; }
            BlockState have = mc.level.getBlockState(p.set(wx, wy, wz));
            if (have.isAir()) continue;
            String id = Materials.idOf(have.getBlock());
            if (c != 0 && MaterialMap.sameBlock(id, MaterialMap.blockId(bp.palette[c - 1]))) continue;   // already right
            boolean water = wet(have) && !solid(have);
            if (!solid(have) && !(c == 0 && water)) continue;   // grass and the like are simply replaced; water only matters indoors
            dig.merge(id, 1, Integer::sum); r.digTotal++;
            double dx = wx + 0.5 - mc.player.getX(), dy = wy + 0.5 - mc.player.getY(), dz = wz + 0.5 - mc.player.getZ();
            if (found.size() < 200_000) found.add(new long[]{p.asLong(), (long) ((dx * dx + dy * dy + dz * dz) * 16)});
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(dig.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        for (Map.Entry<String, Integer> e : sorted) r.dig.put(e.getKey(), e.getValue());
        found.sort((a, b) -> Long.compare(a[1], b[1]));
        for (int i = 0; i < Math.min(MAX_BOXES, found.size()); i++) r.spots.add(BlockPos.of(found.get(i)[0]));
        int low = bottomLayer(bp);
        for (int z = 0; z < bp.sz; z++) for (int x = 0; x < bp.sx; x++) {
            if (bp.cells[bp.index(x, low, z)] == 0) continue;
            int wx = s.ox + x, wz = s.oz + z;
            if (!mc.level.getChunkSource().hasChunk(wx >> 4, wz >> 4)) continue;
            r.bottom++;
            int deep = 0;
            while (deep < 32 && !ground(mc, p.set(wx, s.oy + low - 1 - deep, wz))) deep++;
            if (deep > 0) { r.gaps++; r.deepest = Math.max(r.deepest, deep); }
        }
        return r;
    }
    private static boolean ground(Minecraft mc, BlockPos p) { BlockState b = mc.level.getBlockState(p); return solid(b) && !wet(b); }

    /** How far to move the build up (or down, negative) for the least digging and filling. 0 when it's best where it is. */
    public static int bestHeight() {
        Session s = BuildBlueprintClient.SESSION;
        Minecraft mc = Minecraft.getInstance();
        if (!s.loaded() || mc.level == null || tooBig()) return 0;
        Blueprint bp = s.blueprint();
        boolean[] in = inside(bp);
        int low = bottomLayer(bp), step = Math.max(1, (int) Math.ceil(Math.sqrt(bp.sx * (double) bp.sz * bp.sy / 60_000)));   // big builds: every 2nd, 3rd... column
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        long best = Long.MAX_VALUE; int at = 0;
        for (int d = -REACH; d <= REACH; d++) {
            long cost = 0;
            for (int z = 0; z < bp.sz; z += step) for (int x = 0; x < bp.sx; x += step) {
                int wx = s.ox + x, wz = s.oz + z;
                if (!mc.level.getChunkSource().hasChunk(wx >> 4, wz >> 4)) continue;
                for (int y = 0; y < bp.sy; y++) {
                    int i = bp.index(x, y, z);
                    if (bp.cells[i] == 0 && !in[i]) continue;
                    if (solid(mc.level.getBlockState(p.set(wx, s.oy + d + y, wz)))) cost += 2;
                }
                if (bp.cells[bp.index(x, low, z)] != 0) for (int k = 0; k < 8 && !ground(mc, p.set(wx, s.oy + d + low - 1 - k, wz)); k++) cost += 3;   // hanging in the air looks worse than some digging
            }
            if (cost < best || (cost == best && Math.abs(d) < Math.abs(at))) { best = cost; at = d; }
        }
        return at;
    }

    /** One line for right after placing, or null when there's room. */
    public static String warning() {
        Session s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || s.blueprint().cells.length > 300_000) return null;
        Result r = check();
        if (r == null || r.digTotal == 0) return null;
        return r.digTotal == 1 ? "1 block is in the way" : r.digTotal + " blocks are in the way";
    }

    /** Boxes in the world around what has to go, while "Show in the world" is on. */
    static List<AABB> boxes() {
        if (!showing) return Collections.emptyList();
        long now = System.nanoTime();
        if (now >= nextLook) {   // looks again about every second (less often for big builds, so it never slows the game)
            List<AABB> out = new ArrayList<>();
            Result r = check();
            if (r == null || !BuildBlueprintClient.SESSION.loaded()) showing = false;
            else {
                for (BlockPos b : r.spots) out.add(new AABB(b.getX(), b.getY(), b.getZ(), b.getX() + 1, b.getY() + 1, b.getZ() + 1));
                if (r.digTotal == 0) { showing = false; Chat.bar("Nothing is in the way any more"); }
            }
            boxes = out;
            nextLook = System.nanoTime() + Math.max(1_000_000_000L, (System.nanoTime() - now) * 30);
        }
        return boxes;
    }
    static void toggle() { showing = !showing; nextLook = 0; }
}
