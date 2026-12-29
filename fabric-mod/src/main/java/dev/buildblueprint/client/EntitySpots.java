package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.Session;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * Item frames, glow item frames, paintings, armor stands, boats and minecarts from a schematic. They are entities, not blocks, so they are
 * checked on their own: is there one of the right kind at its spot (and, for a frame, holding the right item)?
 */
public final class EntitySpots {
    private EntitySpots() {}
    private static List<AABB> left = new ArrayList<>();
    /** Where decorations still have to go (drawn as outlines). */
    public static List<AABB> left() {
        if (!SpaceCheck.showing) return left;
        List<AABB> all = new ArrayList<>(left); all.addAll(SpaceCheck.boxes());   // Space check: what has to go, in the same boxes
        return all;
    }

    /** An entity's id, like "minecraft:item_frame". */
    static String typeOf(Entity en) { return BuiltInRegistries.ENTITY_TYPE.getKey(en.getType()).toString(); }
    /** The item in an item frame (its id), or null. */
    static String frameItem(Entity en) {
        if (!(en instanceof net.minecraft.world.entity.decoration.ItemFrame)) return null;
        net.minecraft.world.item.ItemStack st = ((net.minecraft.world.entity.decoration.ItemFrame) en).getItem();
        return st.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(st.getItem()).toString();
    }

    /** Adds the decorations to the materials: item id -> {still to place, total}. */
    public static void count(Blueprint bp, Session s, Minecraft mc, Map<String, int[]> per) {
        List<AABB> out = new ArrayList<>();
        for (Blueprint.Ent e : bp.entities) {
            double x = s.ox + e.x, y = s.oy + e.y, z = s.oz + e.z;
            boolean stand = e.type.endsWith("armor_stand"), vehicle = Blueprint.vehicle(e.type);
            AABB box = stand ? new AABB(x - 0.4, y, z - 0.4, x + 0.4, y + 1.98, z + 0.4)
                    : vehicle ? new AABB(x - 0.7, y, z - 0.7, x + 0.7, y + 0.7, z + 0.7)   // boats and minecarts sit on the ground
                    : new AABB(x - 0.55, y - 0.55, z - 0.55, x + 0.55, y + 0.55, z + 0.55);
            boolean have = false, itemOk = e.item == null;
            for (Entity en : mc.level.getEntities((Entity) null, box.inflate(0.2), q -> true)) {
                if (!Blueprint.sameEntity(e.type, BuiltInRegistries.ENTITY_TYPE.getKey(en.getType()).toString())) continue;
                have = true;
                if (e.item != null && en instanceof net.minecraft.world.entity.decoration.ItemFrame f
                        && BuiltInRegistries.ITEM.getKey(f.getItem().getItem()).toString().equals(e.item)) itemOk = true;
            }
            int[] r = per.computeIfAbsent(e.itemId(), k -> new int[2]);
            r[1]++; if (!have) r[0]++;
            if (e.item != null) { int[] ri = per.computeIfAbsent(e.item, k -> new int[2]); ri[1]++; if (!itemOk) ri[0]++; }
            if (!have || !itemOk) out.add(box);
        }
        left = out;
    }
}
