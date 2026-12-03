package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.BlueprintCodec;
import dev.buildblueprint.core.sync.Proto;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * Builds on the server (when the server has the Build Blueprint plugin or server mod): your placed build is shared with
 * the other players who have the mod, theirs show up for you (Build with friends lists them, with Join), and you can
 * invite a player in game. On a server without it, nothing here does anything.
 */
public final class SyncClient {
    private SyncClient() {}

    /** Set by this Minecraft version's network part; null = this version can't talk to the server part yet. */
    public static volatile java.util.function.Consumer<byte[]> sender;
    public static volatile java.util.function.BooleanSupplier canSend;

    /** A build another player shares. */
    public static final class Other {
        public final String owner, id, code, name; public final int x, y, z, sx, sy, sz, parts;
        Other(String owner, String id, String code, String name, int x, int y, int z, int sx, int sy, int sz, int parts) {
            this.owner = owner; this.id = id; this.code = code; this.name = name; this.x = x; this.y = y; this.z = z; this.sx = sx; this.sy = sy; this.sz = sz; this.parts = parts;
        }
    }

    private static Object conn;              // the connection we said hello on
    private static int helloTries;
    private static boolean available;        // the server answered: it has the server part
    private static String kind = "";
    private static final Map<String, Other> OTHERS = new LinkedHashMap<>();
    private static final Map<String, Proto.Assembler> INCOMING = new HashMap<>();
    private static final List<String[]> INVITES = new ArrayList<>();   // {from, id}
    private static List<String> players = new ArrayList<>();
    private static String sharedKey, sharedId;   // what we share now (key = which build, where)
    // the server's build gallery: {file, bytes}; may we add to it; files coming in; the last message for the screen
    private static List<String[]> gallery = new ArrayList<>();
    private static boolean galleryCanAdd;
    private static final Map<String, Proto.Assembler> GALLERY_IN = new HashMap<>();
    private static volatile String note = "";
    static volatile String lastSaved = "";   // the last server build saved (for the test)
    private static int tick;
    // version 2 servers (1.12.0): likes on server builds and the weekly challenge
    private static int serverVersion;
    private static final Map<String, int[]> LIKES = new HashMap<>();   // file -> {count, 1 when I liked it}
    private static String chFile = "", chWeek = "";                   // this week's challenge ("" = none)
    private static List<String[]> chBoard = new ArrayList<>();         // {name, percent, finished 0/1}
    private static int chPlace, chPercent;
    private static String chWanted = "";                               // the challenge file we asked to download
    private static int lastSentPlaced = -1;

    public static boolean available() { return available; }
    public static String serverKind() { return kind; }
    public static List<Other> others() { return new ArrayList<>(OTHERS.values()); }
    public static List<String> players() { return players; }
    public static List<String[]> invites() { return INVITES; }
    public static List<String[]> gallery() { return gallery; }
    public static boolean canAddToGallery() { return galleryCanAdd; }
    /** The server has likes and the weekly challenge (its server part is 1.12.0 or newer). */
    public static boolean social() { return available && serverVersion >= 2; }
    public static int likes(String file) { int[] l = LIKES.get(file); return l == null ? 0 : l[0]; }
    public static boolean liked(String file) { int[] l = LIKES.get(file); return l != null && l[1] == 1; }
    public static void like(String file) { if (social() && !"demo".equals(kind)) send(Proto.like(file)); }
    public static String challengeFile() { return chFile; }
    public static String challengeWeek() { return chWeek; }
    public static List<String[]> challengeBoard() { return chBoard; }
    public static int challengePlace() { return chPlace; }
    public static int challengePercent() { return chPercent; }
    public static void askChallenge() { if (social() && !"demo".equals(kind)) send(Proto.challengeReq()); }
    /** Gets this week's challenge build into Saved builds; building it then counts for the leaderboard. */
    public static String getChallenge() {
        if (chFile.isEmpty()) return "";
        chWanted = chFile;
        return getFromGallery(chFile);
    }
    /** Is this the challenge build (the one saved from it, or one named like it)? */
    static boolean isChallenge(Blueprint bp) {
        if (chFile.isEmpty() || bp == null || bp.name == null) return false;
        String n = bp.name.trim();
        String[] saved = Settings.challengeBuild.split("\\|", 3);   // week|file|saved name
        if (saved.length == 3 && saved[0].equals(chWeek) && saved[1].equals(chFile) && saved[2].equalsIgnoreCase(n)) return true;
        return n.equalsIgnoreCase(galleryName(chFile));
    }
    /** Now and then: tell the server how much of the challenge build is placed (when it changed). */
    private static void reportProgress() {
        var s = BuildBlueprintClient.SESSION;
        if (!social() || chFile.isEmpty() || !s.loaded() || !s.locked || !isChallenge(s.blueprint())) return;
        int all = Materials.wholeTotal(), placed = Materials.wholePlaced();
        if (all <= 0 || placed == lastSentPlaced) return;
        lastSentPlaced = placed;
        send(Proto.progress(chFile, placed, all));
    }
    /** The last message about the server builds (once), or "". */
    public static String takeNote() { String n = note; note = ""; return n; }

    public static void init() { net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> Safe.run("server builds", () -> tick(mc))); }

    /** Every client tick. */
    public static void tick(Minecraft mc) {
        Object c = mc.getConnection();
        if (c == null) { if (conn != null) reset(); return; }
        if (c != conn) { reset(); conn = c; helloTries = 0; tick = 0; }
        if (sender == null) return;
        tick++;
        if (!available) {   // say hello now and then until the server answers (or give up after a few tries)
            // ask even when the server hasn't announced the channel: older Paper and Fabric servers only do that after we do,
            // and a server without the server part just ignores the message
            if (helloTries < 5 && tick % 100 == 20) { helloTries++; send(Proto.hello("client")); }
            return;
        }
        if (tick % 20 == 0) shareNow();
        if (tick % 600 == 300) { if (chFile.isEmpty() ? tick < 1300 : tick % 12000 == 300) askChallenge(); reportProgress(); }   // every 30 seconds
    }

    private static void reset() { serverVersion = 0; LIKES.clear(); chFile = ""; chWeek = ""; chBoard = new ArrayList<>(); chPlace = chPercent = 0; chWanted = ""; lastSentPlaced = -1; conn = null; available = false; kind = ""; OTHERS.clear(); INCOMING.clear(); INVITES.clear(); players = new ArrayList<>(); sharedKey = null; sharedId = null; gallery = new ArrayList<>(); galleryCanAdd = false; GALLERY_IN.clear(); }

    private static void send(byte[] d) { try { if (sender != null) sender.accept(d); } catch (Exception e) { System.out.println("[Build Blueprint] couldn't send to the server: " + e); } }

    /** Share the placed build (or stop sharing) so it matches what you have now. */
    private static void shareNow() {
        var s = BuildBlueprintClient.SESSION;
        String key = Settings.shareBuilds && s.loaded() && s.locked ? System.identityHashCode(s.blueprint()) + "@" + s.ox + "," + s.oy + "," + s.oz + "/" + Coop.parts : null;
        if (java.util.Objects.equals(key, sharedKey)) return;
        if (sharedId != null) send(Proto.unshare(sharedId));
        sharedKey = key; sharedId = null;
        if (key == null) return;
        sharedId = Long.toString(System.nanoTime() & 0xFFFFFFFFL, 36);
        String code = "BBCOOP:" + s.ox + "," + s.oy + "," + s.oz + "," + Math.max(1, Coop.parts) + "," + Coop.split + " " + Copier.appCode(s.blueprint());
        List<byte[]> parts = Proto.split(Proto.gzip(code));
        for (int i = 0; i < parts.size(); i++) send(Proto.share(sharedId, i, parts.size(), parts.get(i)));
    }

    /** Asks the server who else has the mod (the answer comes a moment later). */
    public static void askPlayers() { if (available && !"demo".equals(kind)) send(Proto.playersReq()); }

    /** Asks the server for its builds (the list comes a moment later; old servers don't answer). */
    public static void askGallery() { if (available && !"demo".equals(kind)) send(Proto.galleryReq()); }

    /** Downloads one of the server's builds into Saved builds. */
    public static String getFromGallery(String file) {
        if (!available || "demo".equals(kind)) return "";
        send(Proto.galleryGet(file));
        return "Downloading " + galleryName(file) + "...";
    }

    /** "Spawn_castle.schem" -> "Spawn Castle". */
    public static String galleryName(String file) {
        String n = file.contains(".") ? file.substring(0, file.lastIndexOf('.')) : file;
        return SavedBuilds.pretty(n);
    }

    /** Ops: adds the build you have loaded to the server builds. Returns a message for the screen. */
    public static String addToGallery() {
        if (!available) return "This server doesn't have the Build Blueprint server part.";
        if (!galleryCanAdd) return "Only ops can add builds to the server builds.";
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded()) return "Load a build first (Saved builds), then add it.";
        Blueprint bp = s.blueprint();
        String name = bp.name == null || bp.name.trim().isEmpty() ? "My build" : bp.name.trim();
        List<byte[]> parts = Proto.split(Proto.gzip(name + "\n" + BlueprintCodec.encode(bp) + "\n"));
        for (int i = 0; i < parts.size(); i++) send(Proto.galleryAdd(name, i, parts.size(), parts.get(i)));
        return "Adding \"" + name + "\"...";
    }

    /** Invites a player to your placed build. Returns a message for the screen. */
    public static String invite(String name) {
        if (!available) return "This server doesn't have the Build Blueprint server part.";
        var s = BuildBlueprintClient.SESSION;
        if (!s.loaded() || !s.locked) return "Place your build first (Delete), then invite.";
        if (!Settings.shareBuilds) return "Turn on Share my build (Settings > Extras) to invite.";
        shareNow();
        if (sharedId == null) return "Couldn't share your build.";
        send(Proto.invite(name, sharedId));
        return "Invited " + name + "!";
    }

    /** Load another player's build in their spot, as a co-op build. */
    public static void join(Other o) {
        CoopScreen.joinCoop(o.code);
        INVITES.removeIf(i -> i[0].equals(o.owner));
    }

    public static Other byOwner(String owner, String id) { return OTHERS.get(owner + "/" + id); }

    /** A message from the server (on the client thread). */
    public static void receive(byte[] raw) {
        Proto.Msg m;
        try { m = Proto.decode(raw); } catch (Exception e) { return; }
        switch (m.type) {
            case Proto.HELLO:
                available = true; kind = m.a; serverVersion = m.version;
                System.out.println("[Build Blueprint] this server has the Build Blueprint server part (" + m.a + ")");
                break;
            case Proto.PLAYERS: if (!"demo".equals(kind)) players = m.names; break;
            case Proto.BUILD: {
                String key = m.a + "/" + m.b;
                try {
                    if (m.part == 0) INCOMING.put(key, new Proto.Assembler(m.total));
                    Proto.Assembler a = INCOMING.get(key);
                    if (a == null) break;
                    byte[] all = a.add(m.part, m.data);
                    if (all == null) break;
                    INCOMING.remove(key);
                    String code = Proto.gunzip(all);
                    int[] h = CoopScreen.parseHeader(code);
                    if (h == null) break;
                    Blueprint bp = BlueprintCodec.decode(SavedBuilds.parsePasted(code));
                    String name = bp.name == null || bp.name.trim().isEmpty() ? "a build" : bp.name;
                    OTHERS.put(key, new Other(m.a, m.b, code, name, h[0], h[1], h[2], bp.sx, bp.sy, bp.sz, h[3]));
                } catch (Exception e) { INCOMING.remove(key); System.out.println("[Build Blueprint] couldn't read " + m.a + "'s build: " + e); }
                break;
            }
            case Proto.REMOVED: OTHERS.remove(m.a + "/" + m.b); break;
            case Proto.GALLERY: {
                if ("demo".equals(kind)) break;
                galleryCanAdd = "1".equals(m.a);
                List<String[]> g = new ArrayList<>();
                for (String n : m.names) { int bar = n.lastIndexOf('|'); if (bar > 0) g.add(new String[]{n.substring(0, bar), n.substring(bar + 1)}); }
                gallery = g;
                break;
            }
            case Proto.GALLERY_FILE: {
                try {
                    if (m.part == 0) GALLERY_IN.put(m.a, new Proto.Assembler(m.total));
                    Proto.Assembler a = GALLERY_IN.get(m.a);
                    if (a == null) break;
                    byte[] all = a.add(m.part, m.data);
                    if (all == null) break;
                    GALLERY_IN.remove(m.a);
                    String saved;
                    if (m.a.toLowerCase(java.util.Locale.ROOT).endsWith(".bbp")) {   // "name\nbuild data", the Saved builds format
                        String text = new String(all, java.nio.charset.StandardCharsets.UTF_8);
                        int nl = text.indexOf('\n');
                        String name = nl > 0 ? text.substring(0, nl).trim() : galleryName(m.a), data = (nl > 0 ? text.substring(nl + 1) : text).trim();
                        BlueprintCodec.decode(data);   // checks it
                        saved = SavedBuilds.save(name, data).name();
                    } else saved = SavedBuilds.importFile(m.a, all);
                    note = "Saved \"" + saved + "\" in Saved builds.";
                    if (m.a.equals(chWanted)) { Settings.challengeBuild = chWeek + "|" + chFile + "|" + saved; Settings.save(); chWanted = ""; note = "Saved \"" + saved + "\": load it and build it. Your progress counts once it's placed."; }
                    lastSaved = saved;
                    Chat.ok(note);
                } catch (Exception e) { GALLERY_IN.remove(m.a); note = "Couldn't read " + m.a + ": " + e.getMessage(); }
                break;
            }
            case Proto.NOTE: note = m.a; Chat.say(m.a); break;
            case Proto.LIKES: {
                if ("demo".equals(kind)) break;
                for (String r : m.names) {
                    String[] p = r.split("\\|");
                    if (p.length < 3) continue;
                    String file = r.substring(0, r.length() - p[p.length - 1].length() - p[p.length - 2].length() - 2);
                    try { LIKES.put(file, new int[]{Integer.parseInt(p[p.length - 2]), Integer.parseInt(p[p.length - 1])}); } catch (NumberFormatException ignored) {}
                }
                break;
            }
            case Proto.CHALLENGE: {
                if ("demo".equals(kind)) break;
                chFile = m.a; chWeek = m.b; chPlace = m.part; chPercent = m.total;
                List<String[]> b = new ArrayList<>();
                for (String r : m.names) { String[] p = r.split("\\|"); if (p.length >= 3) b.add(p); }
                chBoard = b;
                break;
            }
            case Proto.INVITED: {
                INVITES.removeIf(i -> i[0].equals(m.a));
                INVITES.add(new String[]{m.a, m.b});
                Chat.ok(m.a + " invited you to build together! Open the menu > Build with friends to join.");
                Chat.ding(false);
                break;
            }
            default: break;
        }
    }

    /** Screenshot tour only (UiTest): example players, builds and an invite, so the pictures show what the screens look like on a busy server. */
    static void demo(boolean on) {
        if (!on) { reset(); return; }
        available = true; kind = "demo";
        players = new ArrayList<>(java.util.Arrays.asList("Alex", "Steve", "Sam"));
        OTHERS.clear();
        OTHERS.put("Alex/a", new Other("Alex", "a", "", "Castle Keep", 120, 64, -40, 31, 24, 31, 2));
        OTHERS.put("Sam/b", new Other("Sam", "b", "", "Treehouse", -60, 70, 200, 15, 20, 15, 1));
        INVITES.clear();
        INVITES.add(new String[]{"Alex", "a"});
        gallery = new ArrayList<>(java.util.Arrays.asList(new String[]{"Spawn_Castle.schem", "52114"}, new String[]{"Market Stall.bbp", "3120"}, new String[]{"Lighthouse.litematic", "18760"}));
        galleryCanAdd = true;
        serverVersion = 2;
        LIKES.clear(); LIKES.put("Spawn_Castle.schem", new int[]{7, 1}); LIKES.put("Lighthouse.litematic", new int[]{3, 0});
        chFile = "Lighthouse.litematic"; chWeek = "2026-W49"; chPlace = 3; chPercent = 64;
        chBoard = new ArrayList<>(java.util.Arrays.asList(new String[]{"Alex", "100", "1"}, new String[]{"Sam", "82", "0"}, new String[]{"Steve", "64", "0"}));
    }

    /** The other players' builds you're standing in or next to (for the corner list). */
    public static Other near(Minecraft mc) {
        if (mc.player == null || OTHERS.isEmpty()) return null;
        double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
        for (Other o : OTHERS.values())
            if (px > o.x - 16 && px < o.x + o.sx + 16 && pz > o.z - 16 && pz < o.z + o.sz + 16 && py > o.y - 32 && py < o.y + o.sy + 32) return o;
        return null;
    }
}
