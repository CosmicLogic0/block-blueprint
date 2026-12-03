package dev.buildblueprint.client;

import dev.buildblueprint.core.MapArt;
import net.minecraft.client.Minecraft;

/**
 * Map art helper: for map art put in the world with "Build here (map grid)", the corner list says which map of the art
 * you are standing on, and how to make that map (zoomed-out art needs the map zoomed out after making it).
 * The art is remembered by its name and spot (Settings.mapArt), so it still works after a restart.
 */
public final class MapHelp {
    private MapHelp() {}

    /** Remember map art just placed: its name, where it starts on the grid, its zoom and how many maps across / down. */
    public static void placed(String name, int gx, int gz, int zoom, int mapsW, int mapsH) {
        Settings.mapArt = gx + "," + gz + "," + zoom + "," + mapsW + "," + mapsH + "," + (name == null ? "" : name.replace(',', ' '));
        Settings.save();
    }

    /** The map art being built, or null: {grid x, grid z, zoom, maps across, maps down}. */
    static int[] art() {
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || !s.locked || Settings.mapArt == null || Settings.mapArt.isEmpty()) return null;
        String[] p = Settings.mapArt.split(",", 6);
        if (p.length < 6) return null;
        try {
            int[] a = {Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4])};
            String name = s.blueprint().name == null ? "" : s.blueprint().name.replace(',', ' ');
            if (!name.equals(p[5])) return null;   // another build
            int mb = MapArt.mapBlocks(a[2]);
            if (s.ox != a[0] || s.oz > a[1] || s.oz + s.blueprint().sz < a[1] + mb * a[4]) return null;   // moved since
            return a;
        } catch (NumberFormatException e) { return null; }
    }

    /**
     * The lines for the corner list: where you are on the map art and what to do there. Empty when this isn't map art
     * or you aren't on it.
     */
    public static String[] lines() {
        int[] a = art();
        Minecraft mc = Minecraft.getInstance();
        if (a == null || mc.player == null) return new String[0];
        int mb = MapArt.mapBlocks(a[2]);
        int col = Math.floorDiv((int) Math.floor(mc.player.getX()) - a[0], mb), row = Math.floorDiv((int) Math.floor(mc.player.getZ()) - a[1], mb);
        if (col < 0 || row < 0 || col >= a[3] || row >= a[4]) return new String[0];
        int n = row * a[3] + col + 1, all = a[3] * a[4];
        String where = all == 1 ? "Map art: you're on the map" : "Map art: you're on map " + n + " of " + all;
        if (a[2] == 0) return new String[]{where, "Use an empty map here to make it"};
        return new String[]{where, a[2] == 1 ? "Make a map here, then zoom it out once" : "Make a map here, then zoom it out " + a[2] + " times"};
    }
}
