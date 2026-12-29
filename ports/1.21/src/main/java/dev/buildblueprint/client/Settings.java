package dev.buildblueprint.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

/** Player preferences, saved in .minecraft/config/buildblueprint/settings.properties. */
public final class Settings {
    private Settings() {}

    public static boolean hudShow = true;      // the list in the corner
    public static boolean hudRight = false;    // which corner
    public static int hudScale = 50;           // percent
    public static int hudX = -1, hudY = 0;     // dragged somewhere else: thousandths of the free room (-1 = in the corner)
    public static boolean hudCompact = false;  // the corner list without pictures, in short lines
    public static boolean hudMarks = true;     // a check mark on blocks you have enough of, not only a color
    public static int hudLines = 8;            // item rows in the list
    public static boolean hudBar = true;       // progress bar
    public static boolean hudHints = true;     // key hints under the list
    public static String matMode = "auto";     // auto | layer | all
    public static int ghostAlpha = 55;         // percent opacity of the see-through blocks
    public static int range = 96;              // preview distance in blocks
    public static boolean nearLayers = false;  // before placing: only the layers around your height (lighter for big builds)
    public static int autoSpeed = 1;           // Auto-build: 0 slow, 1 normal, 2 fast, 3 very fast, 4 max
    public static boolean blankWorld = false;  // building in an empty world: anything in the build area that shouldn\'t be there is a mistake
    public static boolean redOutline = true;   // red boxes on blocks in the way
    public static boolean brokenWarn = true;   // say so, and point at it, when a block of the build that was done gets broken
    public static boolean checkFacing = true;  // blocks only count when they face the right way (stairs, logs, slabs...)
    public static boolean autoLayer = true;    // move to the next layer when one is finished
    public static boolean startLayer1 = true;  // loading a build starts on layer 1
    public static boolean nextHint = true;     // highlight the next block to place
    public static boolean ghostPick = true;    // middle-click a ghost block to hold it
    public static boolean preview3d = true;    // the turning picture of a build in Saved builds
    public static boolean chestFinder = true;  // highlight chests that hold blocks you need
    public static boolean hudStats = true;
    // Extras (Settings > Extras): off until the player turns them on
    public static boolean rawMats = false;     // "Raw materials" view in the build menu (logs for planks, sand for glass...)
    public static boolean layerMap = false;    // small floor plan of the layer you're on, under the corner list
    public static boolean scaffold = false;    // light blue columns where temporary blocks help to reach floating parts
    public static boolean sounds = true;       // ding when a layer / the build is finished     // build timer + blocks/minute in the corner list

    // Colors (Settings > Colors): numbers are places in Colors.NAMES; ghostColor -1 = the blocks' own colors
    public static int ghostColor = -1, redColor = 0, hintColor = 2, chestColor = 3, scaffoldColor = 5, spotColor = 4;
    // "Show spots for held block": boxes on every spot (nearest 400) that still needs the block in your hand
    public static boolean heldSpots = true;
    // auto-swap: when your stack runs out, the next block the build needs moves into your hand
    public static boolean autoSwap = true;
    // a line in the corner list with an arrow pointing back to the build when you're more than 32 blocks from it
    public static boolean buildArrow = true;
    public static boolean wrongWarn = true;    // say so the moment a wrong block goes in
    public static boolean lowWarn = true;      // "only 5 left" before the block in your hand runs out
    public static boolean ghostHand = false;   // placing on a ghost puts the right block in your hand first
    public static boolean signFill = true;     // the text of a build's signs is written for you
    public static boolean sparkles = true;     // sparkles over the last few blocks of a build
    public static String lang = "";          // the mod's language ("" = the same as the game), see Tr.CHOICES
    public static int colorHelp = 0;           // 0 usual colors, 1 blue and orange instead of green and red, 2 strong contrast
    public static int dayGoal = 0;             // blocks a day you want to place (0 = no goal), see My building
    // "About 2h 10m left at your speed" under the build timer
    public static boolean timeLeft = true;
    // on a server with the Build Blueprint server part: share your placed build with the other players who have the mod
    public static boolean shareBuilds = true;
    // sounds (Settings > Style): which one plays when a layer / the build is done (places in Chat.LAYER_SOUNDS / BUILD_SOUNDS), and how loud (%)
    public static int layerSound = 0, buildSound = 0, soundVolume = 60;
    // the Logic Survival server was put in the Multiplayer list once (on first start) - never again after that
    public static boolean serverOffered = false;
    // the first-time tour of the build menu was shown (or skipped). Players who had the mod before 1.5.1 count as done
    public static boolean tourDone = false;
    public static boolean menuOpened = false;   // opened the Build Blueprint menu at least once (no more join reminders)
    public static String challengeBuild = "";   // the weekly challenge build saved from the server: week|file|saved name
    public static String mapArt = "";           // map art placed on the map grid: x,z,zoom,maps across,maps down,name (MapHelp)
    public static int welcomeShown = 0;         // how many join reminders were shown (at most 3)

    /** Quick setup: 0 = simple (just what you need to build), 1 = the mod's own settings, 2 = every helper on. Colors, sounds and where the list sits stay. */
    public static void setup(int how) {
        boolean simple = how == 0, all = how == 2;
        hudShow = true; hudBar = true; hudMarks = true; hudHints = !simple; hudStats = !simple; hudLines = simple ? 5 : all ? 12 : 8; hudCompact = false;
        nextHint = true; autoLayer = true; startLayer1 = true; ghostPick = true; autoSwap = true; checkFacing = true; redOutline = true; signFill = true;
        heldSpots = !simple; chestFinder = true; buildArrow = !simple; timeLeft = !simple; sparkles = true; brokenWarn = !simple; wrongWarn = true; lowWarn = !simple;
        rawMats = all; layerMap = all; scaffold = all; ghostHand = simple || all;
        dev.buildblueprint.core.Orient.on = checkFacing;
        save();
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("buildblueprint").resolve("settings.properties"); }

    public static void load() {
        dev.buildblueprint.core.Orient.tr = Tr::t;   // wrong-way messages in the game's language
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file())) { p.load(r); } catch (IOException e) { return; }
        hudShow = b(p, "hudShow", hudShow); hudRight = b(p, "hudRight", hudRight); hudScale = i(p, "hudScale", hudScale);
        if (p.getProperty("settingsVersion") == null && hudScale == 100) hudScale = 50;   // 1.2.8: the old default of 100% was too big
        hudX = Math.max(-1, Math.min(1000, i(p, "hudX", hudX))); hudY = Math.max(0, Math.min(1000, i(p, "hudY", hudY))); hudCompact = b(p, "hudCompact", hudCompact); hudMarks = b(p, "hudMarks", hudMarks);
        hudLines = i(p, "hudLines", hudLines); hudBar = b(p, "hudBar", hudBar); hudHints = b(p, "hudHints", hudHints);
        matMode = p.getProperty("matMode", matMode); ghostAlpha = i(p, "ghostAlpha", ghostAlpha); range = i(p, "range", range); nearLayers = b(p, "nearLayers", nearLayers); autoSpeed = Math.max(0, Math.min(4, i(p, "autoSpeed", autoSpeed))); blankWorld = b(p, "blankWorld", blankWorld);
        redOutline = b(p, "redOutline", redOutline); brokenWarn = b(p, "brokenWarn", brokenWarn); autoLayer = b(p, "autoLayer", autoLayer); startLayer1 = b(p, "startLayer1", startLayer1);
        nextHint = b(p, "nextHint", nextHint); ghostPick = b(p, "ghostPick", ghostPick); preview3d = b(p, "preview3d", preview3d); chestFinder = b(p, "chestFinder", chestFinder); checkFacing = b(p, "checkFacing", checkFacing); dev.buildblueprint.core.Orient.on = checkFacing; hudStats = b(p, "hudStats", hudStats); sounds = b(p, "sounds", sounds);
        rawMats = b(p, "rawMats", rawMats); layerMap = b(p, "layerMap", layerMap); scaffold = b(p, "scaffold", scaffold);
        ghostColor = Colors.fix(i(p, "ghostColor", ghostColor), true); redColor = Colors.fix(i(p, "redColor", redColor), false); hintColor = Colors.fix(i(p, "hintColor", hintColor), false);
        chestColor = Colors.fix(i(p, "chestColor", chestColor), false); scaffoldColor = Colors.fix(i(p, "scaffoldColor", scaffoldColor), false);
        spotColor = Colors.fix(i(p, "spotColor", spotColor), false); heldSpots = b(p, "heldSpots", heldSpots); autoSwap = b(p, "autoSwap", autoSwap); buildArrow = b(p, "buildArrow", buildArrow); sparkles = b(p, "sparkles", sparkles); wrongWarn = b(p, "wrongWarn", wrongWarn); signFill = b(p, "signFill", signFill); lowWarn = b(p, "lowWarn", lowWarn); ghostHand = b(p, "ghostHand", ghostHand); timeLeft = b(p, "timeLeft", timeLeft); shareBuilds = b(p, "shareBuilds", shareBuilds);
        layerSound = Math.max(0, Math.min(3, i(p, "layerSound", layerSound))); buildSound = Math.max(0, Math.min(4, i(p, "buildSound", buildSound))); soundVolume = Math.max(0, Math.min(100, i(p, "soundVolume", soundVolume))); serverOffered = b(p, "serverOffered", serverOffered);
        tourDone = b(p, "tourDone", true);   // a settings file from before the tour: they already know the mod
        menuOpened = b(p, "menuOpened", true);   // ...and how to open it
        welcomeShown = i(p, "welcomeShown", 0); dayGoal = Math.max(0, i(p, "dayGoal", 0)); colorHelp = Math.max(0, Math.min(2, i(p, "colorHelp", 0)));
        lang = java.util.Arrays.asList(Tr.CHOICES).contains(p.getProperty("lang", "")) ? p.getProperty("lang", "") : "";
        mapArt = p.getProperty("mapArt", ""); challengeBuild = p.getProperty("challengeBuild", "");
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("settingsVersion", "2"); p.setProperty("dayGoal", "" + dayGoal); p.setProperty("colorHelp", "" + colorHelp); p.setProperty("lang", lang);
        p.setProperty("hudShow", "" + hudShow); p.setProperty("hudRight", "" + hudRight); p.setProperty("hudScale", "" + hudScale);
        p.setProperty("hudX", "" + hudX); p.setProperty("hudY", "" + hudY); p.setProperty("hudCompact", "" + hudCompact); p.setProperty("hudMarks", "" + hudMarks);
        p.setProperty("hudLines", "" + hudLines); p.setProperty("hudBar", "" + hudBar); p.setProperty("hudHints", "" + hudHints);
        p.setProperty("matMode", matMode); p.setProperty("ghostAlpha", "" + ghostAlpha); p.setProperty("range", "" + range); p.setProperty("nearLayers", "" + nearLayers); p.setProperty("autoSpeed", "" + autoSpeed); p.setProperty("blankWorld", "" + blankWorld);
        p.setProperty("redOutline", "" + redOutline); p.setProperty("brokenWarn", "" + brokenWarn); p.setProperty("autoLayer", "" + autoLayer); p.setProperty("startLayer1", "" + startLayer1);
        p.setProperty("nextHint", "" + nextHint); p.setProperty("ghostPick", "" + ghostPick); p.setProperty("preview3d", "" + preview3d); p.setProperty("chestFinder", "" + chestFinder); p.setProperty("checkFacing", "" + checkFacing); p.setProperty("hudStats", "" + hudStats); p.setProperty("sounds", "" + sounds);
        p.setProperty("rawMats", "" + rawMats); p.setProperty("layerMap", "" + layerMap); p.setProperty("scaffold", "" + scaffold);
        p.setProperty("ghostColor", "" + ghostColor); p.setProperty("redColor", "" + redColor); p.setProperty("hintColor", "" + hintColor); p.setProperty("chestColor", "" + chestColor); p.setProperty("scaffoldColor", "" + scaffoldColor);
        p.setProperty("spotColor", "" + spotColor); p.setProperty("heldSpots", "" + heldSpots); p.setProperty("autoSwap", "" + autoSwap); p.setProperty("buildArrow", "" + buildArrow); p.setProperty("sparkles", "" + sparkles); p.setProperty("wrongWarn", "" + wrongWarn); p.setProperty("signFill", "" + signFill); p.setProperty("lowWarn", "" + lowWarn); p.setProperty("ghostHand", "" + ghostHand); p.setProperty("timeLeft", "" + timeLeft); p.setProperty("shareBuilds", "" + shareBuilds); p.setProperty("layerSound", "" + layerSound); p.setProperty("buildSound", "" + buildSound); p.setProperty("soundVolume", "" + soundVolume); p.setProperty("serverOffered", "" + serverOffered); p.setProperty("tourDone", "" + tourDone); p.setProperty("menuOpened", "" + menuOpened); p.setProperty("welcomeShown", "" + welcomeShown); p.setProperty("mapArt", mapArt); p.setProperty("challengeBuild", challengeBuild);
        try { Files.createDirectories(file().getParent()); try (Writer w = Files.newBufferedWriter(file())) { p.store(w, "Build Blueprint settings"); } } catch (IOException ignored) {}
    }

    private static boolean b(Properties p, String k, boolean d) { String v = p.getProperty(k); return v == null ? d : v.equals("true"); }
    private static int i(Properties p, String k, int d) { try { return Integer.parseInt(p.getProperty(k)); } catch (Exception e) { return d; } }
}
