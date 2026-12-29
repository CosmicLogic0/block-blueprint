package dev.buildblueprint.client;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Chest finder: remembers what was inside every chest, barrel or shulker box you open (while you play), so the
 * mod can show which nearby chests hold the blocks you still need. Open a chest once and it's remembered, also after
 * a trip to the Nether or a restart: saved per world in config/buildblueprint/worlds/<world>.chests.
 */
public final class Chests {
    private Chests() {}

    /** chest position -> item id -> count, as last seen. */
    private static Map<BlockPos, Map<String, Integer>> SEEN = new LinkedHashMap<>();
    /** Every dimension of this world: its name -> what was seen there. SEEN is the one you're in. */
    private static final Map<String, Map<BlockPos, Map<String, Integer>>> WORLD = new LinkedHashMap<>();
    private static String worldKey;
    private static boolean changed;
    private static int sinceSave;
    private static final int MAX = 3000;   // chests kept per dimension, the oldest go first
    /** Your ender chest, as last opened (the same in every ender chest, so it counts wherever you are). */
    private static Map<String, Integer> ENDER = new HashMap<>();
    public static Map<String, Integer> ender() { return ENDER; }
    /** The chest, barrel... whose screen is open now, or null. */
    public static BlockPos openAt() { return opening; }
    private static BlockPos opening;           // what you were looking at when the chest screen opened
    private static Object lastScreen;
    private static Object level;

    static void init() { ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("chest finder", () -> tick(mc))); }

    private static void tick(Minecraft mc) {
        if (mc.level != level) {   // another dimension, another world, or left
            if (changed) save();
            level = mc.level;
            String key = mc.level == null ? null : SessionStore.key(mc);
            if (key == null || !key.equals(worldKey)) { WORLD.clear(); ENDER = new HashMap<>(); worldKey = key; if (key != null) read(); }
            SEEN = mc.level == null ? new LinkedHashMap<>() : WORLD.computeIfAbsent(String.valueOf(mc.level.dimension()), (String k) -> new LinkedHashMap<>());
        }
        if (changed && ++sinceSave > 600) save();   // every half minute at most
        if (mc.level == null) return;
        var sc = Mc.screen();
        if (sc != lastScreen) {
            lastScreen = sc;
            opening = null;
            if (sc instanceof AbstractContainerScreen<?> && !(sc instanceof InventoryScreen) && !(sc instanceof CreativeModeInventoryScreen)
                    && mc.hitResult instanceof BlockHitResult bh && mc.hitResult.getType() == HitResult.Type.BLOCK) opening = bh.getBlockPos();
        }
        if (opening == null || !(sc instanceof AbstractContainerScreen<?> cs)) return;
        if (mc.level.getBlockEntity(opening) == null) return;
        Map<String, Integer> c = new HashMap<>();
        for (Slot s : cs.getMenu().slots) {
            if (s.container instanceof Inventory) continue;     // your own inventory rows
            ItemStack st = s.getItem();
            if (st.isEmpty()) continue;
            c.merge(BuiltInRegistries.ITEM.getKey(st.getItem()).toString(), st.getCount(), Integer::sum);
        }
        if (mc.level.getBlockState(opening).getBlock() == net.minecraft.world.level.block.Blocks.ENDER_CHEST) { if (!c.equals(ENDER)) { ENDER = c; changed = true; } return; }
        BlockPos at = opening.immutable();
        if (c.equals(SEEN.get(at))) return;
        SEEN.remove(at);   // so it counts as the newest
        SEEN.put(at, c);
        while (SEEN.size() > MAX) SEEN.remove(SEEN.keySet().iterator().next());
        changed = true;
    }

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("worlds").resolve(worldKey.replaceAll("[^A-Za-z0-9._-]+", "_") + ".chests");
    }

    /** One line per chest: dimension, x,y,z, then item=count pairs. The ender chest is the line that starts with "ender". */
    private static void save() {
        changed = false; sinceSave = 0;
        if (worldKey == null) return;
        StringBuilder sb = new StringBuilder();
        line(sb, "ender", "0,0,0", ENDER);
        for (Map.Entry<String, Map<BlockPos, Map<String, Integer>>> d : WORLD.entrySet())
            for (Map.Entry<BlockPos, Map<String, Integer>> e : d.getValue().entrySet())
                line(sb, d.getKey(), e.getKey().getX() + "," + e.getKey().getY() + "," + e.getKey().getZ(), e.getValue());
        try {
            java.nio.file.Files.createDirectories(file().getParent());
            java.nio.file.Files.write(file(), sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }
    private static void line(StringBuilder sb, String dim, String at, Map<String, Integer> items) {
        sb.append(dim).append('\t').append(at).append('\t');
        boolean first = true;
        for (Map.Entry<String, Integer> i : items.entrySet()) { if (!first) sb.append(' '); first = false; sb.append(i.getKey()).append('=').append(i.getValue()); }
        sb.append('\n');
    }
    private static void read() {
        try {
            if (!java.nio.file.Files.exists(file())) return;
            for (String l : java.nio.file.Files.readAllLines(file(), java.nio.charset.StandardCharsets.UTF_8)) {
                String[] p = l.split("\t", -1);
                if (p.length < 3) continue;
                Map<String, Integer> items = new HashMap<>();
                for (String it : p[2].split(" ")) { int q = it.lastIndexOf('='); if (q > 0) items.put(it.substring(0, q), Integer.parseInt(it.substring(q + 1))); }
                if (p[0].equals("ender")) { ENDER = items; continue; }
                String[] c = p[1].split(",");
                WORLD.computeIfAbsent(p[0], (String k) -> new LinkedHashMap<>()).put(new BlockPos(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2])), items);
            }
        } catch (Exception ignored) {}   // a damaged file: chests are simply remembered again as you open them
    }

    /** How many of an item are in remembered chests within range blocks of you, and in how many chests. */
    public static int[] nearby(String itemId, double range) {
        Minecraft mc = Minecraft.getInstance();
        int n = 0, chests = 0;
        if (mc.player == null) return new int[]{0, 0};
        for (Map.Entry<BlockPos, Map<String, Integer>> e : SEEN.entrySet()) {
            Integer k = e.getValue().get(itemId);
            if (k == null || k <= 0) continue;
            if (d2(e.getKey(), mc.player.position()) > range * range) continue;
            n += k; chests++;
        }
        return new int[]{n, chests};
    }

    /** Everything in the remembered chests within range blocks of you. */
    public static Map<String, Integer> allNearby(double range) {
        Minecraft mc = Minecraft.getInstance();
        Map<String, Integer> out = new HashMap<>();
        if (mc.player == null) return out;
        for (Map.Entry<BlockPos, Map<String, Integer>> e : SEEN.entrySet())
            if (d2(e.getKey(), mc.player.position()) <= range * range) for (Map.Entry<String, Integer> i : e.getValue().entrySet()) out.merge(i.getKey(), i.getValue(), Integer::sum);
        return out;
    }

    /** Remembered chests near you that hold something the blueprint still needs (you don't carry enough of). */
    public static java.util.List<BlockPos> useful(double range) {
        Minecraft mc = Minecraft.getInstance();
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        if (mc.player == null || mc.level == null) return out;
        java.util.Set<String> missing = new java.util.HashSet<>();
        for (Materials.Row r : Materials.rows()) if (r.missing() > 0) missing.add(r.id());
        if (missing.isEmpty()) return out;
        for (Map.Entry<BlockPos, Map<String, Integer>> e : SEEN.entrySet()) {
            if (d2(e.getKey(), mc.player.position()) > range * range) continue;
            if (mc.level.getBlockEntity(e.getKey()) == null) continue;   // chest was broken
            for (String id : e.getValue().keySet()) if (missing.contains(id)) { out.add(e.getKey()); break; }
        }
        return out;
    }

    /** What was last seen in the chest at this spot, or null. */
    public static Map<String, Integer> seenAt(BlockPos p) { return SEEN.get(p.immutable()); }

    public static int remembered() { return SEEN.size(); }

    private static double d2(BlockPos p, net.minecraft.world.phys.Vec3 v) { double x = p.getX() + 0.5 - v.x, y = p.getY() + 0.5 - v.y, z = p.getZ() + 0.5 - v.z; return x * x + y * y + z * z; }
}
