package dev.buildblueprint.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

/**
 * Settings, kept short: "Basics" has what most people change (how the ghost blocks look, the corner list, the helpers),
 * "More" has the fine-tuning, "Extras" has helpers that are off until you turn them on. Every button says what it does
 * when you hover it.
 */
public class SettingsScreen extends BbScreen {
    private final Screen parent;
    static boolean more = false;   // which page, remembered while the game runs
    static boolean extras = false; // the "Extras" page: helpers that are off until you turn them on
    static boolean colors = false; // the "Colors" page

    public SettingsScreen(Screen parent) { super(Component.literal(Tr.t("Build Blueprint settings"))); this.parent = parent; }

    @Override public boolean isPauseScreen() { return false; }

    private static String onOff(boolean b) { return b ? "ON" : "OFF"; }
    private static int next(int v, int... opts) { for (int i = 0; i < opts.length; i++) if (opts[i] == v) return opts[(i + 1) % opts.length]; return opts[0]; }

    private record Opt(Supplier<String> label, Runnable click, String tip) {}
    private final List<Opt> opts = new ArrayList<>();
    private void opt(Supplier<String> label, Runnable click, String tip) { opts.add(new Opt(label, click, tip)); }

    private int colW() { return Math.min(170, (width - 40) / 2); }
    private int cols() { return width >= 380 ? 2 : 1; }
    private int top() { return 58; }
    /** Rows sit closer together when a page has more of them than the window has room for. */
    private int rowStep() { int rows = Math.max(1, (opts.size() + cols() - 1) / cols()); return Math.max(20, Math.min(24, (height - 44 - top()) / rows)); }

    /** 0 Basics, 1 More, 2 Extras, 3 Style. */
    private static int page() { return colors ? 3 : extras ? 2 : more ? 1 : 0; }
    private static String query = "";   // what's typed in the search box (searches every page)
    private EditBox search;

    private void fill(int page) {
        if (page == 3) {
            opt(() -> "Color help: " + new String[]{"off", "blue and orange", "strong contrast"}[Settings.colorHelp], () -> { Colors.help((Settings.colorHelp + 1) % 3); UiKit.look(Settings.colorHelp); Settings.save(); Mc.setScreen(new SettingsScreen(parent)); },
                    "Blue and orange instead of green and red, everywhere in the mod, if those are hard to tell apart. Strong contrast makes text and panels clearer.");
            opt(() -> "Ghost color: " + Colors.name(Settings.ghostColor), () -> Settings.ghostColor = Colors.next(Settings.ghostColor, true),
                    "Tint the see-through ghost blocks. Normal keeps each block's own colors.");
            opt(() -> "Mistake boxes: " + Colors.name(Settings.redColor), () -> Settings.redColor = Colors.next(Settings.redColor, false),
                    "The color of the boxes on blocks that are in the way or placed the wrong way round.");
            opt(() -> "Next block box: " + Colors.name(Settings.hintColor), () -> Settings.hintColor = Colors.next(Settings.hintColor, false),
                    "The color of the box on the next block to place. It turns green while you hold that block.");
            opt(() -> "Chest boxes: " + Colors.name(Settings.chestColor), () -> Settings.chestColor = Colors.next(Settings.chestColor, false),
                    "The color of the boxes on chests that hold blocks you still need (Chest finder).");
            opt(() -> "Scaffold columns: " + Colors.name(Settings.scaffoldColor), () -> Settings.scaffoldColor = Colors.next(Settings.scaffoldColor, false),
                    "The color of the scaffold hint columns (Settings > Extras).");
            opt(() -> "Held block spots: " + Colors.name(Settings.spotColor), () -> Settings.spotColor = Colors.next(Settings.spotColor, false),
                    "The color of the boxes on the spots that still need the block in your hand.");
            opt(() -> "Layer done sound: " + Chat.LAYER_SOUNDS[Settings.layerSound], () -> { Settings.layerSound = (Settings.layerSound + 1) % Chat.LAYER_SOUNDS.length; Chat.play(false, Settings.layerSound); },
                    "The sound when you finish a layer. Click to hear it.");
            opt(() -> "Build done sound: " + Chat.BUILD_SOUNDS[Settings.buildSound], () -> { Settings.buildSound = (Settings.buildSound + 1) % Chat.BUILD_SOUNDS.length; Chat.play(true, Settings.buildSound); },
                    "The sound when the whole build is done. Click to hear it.");
            opt(() -> "Sound volume: " + Settings.soundVolume + "%", () -> { Settings.soundVolume = next(Settings.soundVolume, 20, 40, 60, 80, 100); Chat.play(false, Settings.layerSound); },
                    "How loud the mod's sounds are. Turn them all off with Sounds in Basics.");
            opt(() -> "Reset colors", () -> { Settings.ghostColor = -1; Settings.redColor = 0; Settings.hintColor = 2; Settings.chestColor = 3; Settings.scaffoldColor = 5; Settings.spotColor = 4; Settings.colorHelp = 0; UiKit.look(0); Mc.setScreen(new SettingsScreen(parent)); },
                    "Back to the mod's usual colors.");
        } else if (page == 2) {
            opt(() -> "Raw materials: " + onOff(Settings.rawMats), () -> Settings.rawMats = !Settings.rawMats,
                    "Adds \"Raw materials\" to the build menu: what to gather for the blocks you still need - logs for planks and stairs, sand for glass, cobblestone to smelt into stone...");
            opt(() -> "Layer map: " + onOff(Settings.layerMap), () -> Settings.layerMap = !Settings.layerMap,
                    "A small map of the layer you're on, seen from above, under the corner list. Colours = still to place, dark green = done, red = wrong, white dot = you.");
            opt(() -> "Scaffold hints: " + onOff(Settings.scaffold), () -> { Settings.scaffold = !Settings.scaffold; Materials.refresh(); },
                    "Parts of a layer that float in the air (overhangs, roofs) get a light blue column showing where to put temporary blocks to reach them.");
            opt(() -> "Blank world: " + onOff(Settings.blankWorld), () -> { Settings.blankWorld = !Settings.blankWorld; Materials.refresh(); },
                    "For building in an empty world: anything inside the build's area that shouldn't be there - stray blocks, water - gets a red box and counts as a mistake to fix, and Auto-build clears it.");
            opt(() -> "Nearby layers only: " + onOff(Settings.nearLayers), () -> Settings.nearLayers = !Settings.nearLayers,
                    "Before you place a build, only draw the layers around your height (3 below your feet to 4 above) instead of all of it. Lighter for big builds, and you can see inside.");
            opt(() -> "Auto-swap blocks: " + onOff(Settings.autoSwap), () -> Settings.autoSwap = !Settings.autoSwap,
                    "When the stack in your hand runs out, the next block the build needs moves into your hand: more of the same first, then the next block to place.");
            opt(() -> "Right block in hand: " + onOff(Settings.ghostHand), () -> Settings.ghostHand = !Settings.ghostHand,
                    "Clicking to place on a ghost block puts the block it needs in your hand first. Still one click for each block.");
            opt(() -> "Low blocks message: " + onOff(Settings.lowWarn), () -> Settings.lowWarn = !Settings.lowWarn,
                    "Says when you have 5 or fewer of the block in your hand and the build needs more.");
            opt(() -> "Fill in signs: " + onOff(Settings.signFill), () -> Settings.signFill = !Settings.signFill,
                    "When you place a sign that has text in the build, its text is written for you.");
            opt(() -> "Arrow to build: " + onOff(Settings.buildArrow), () -> Settings.buildArrow = !Settings.buildArrow,
                    "When you're more than 32 blocks from your build, the corner list shows an arrow pointing back to it and how far it is.");
            opt(() -> "Last block sparkles: " + onOff(Settings.sparkles), () -> Settings.sparkles = !Settings.sparkles,
                    "Sparkles over the last few blocks of a build, so they're easy to find.");
            opt(() -> "Share my build: " + onOff(Settings.shareBuilds), () -> Settings.shareBuilds = !Settings.shareBuilds,
                    "On a server with the Build Blueprint server part, other players with the mod can see and join your placed build.");
            opt(() -> "Time left: " + onOff(Settings.timeLeft), () -> Settings.timeLeft = !Settings.timeLeft,
                    "Under the build timer: a guess of how long the rest of the build will take at your speed. Shows after you've built for a minute.");
        } else if (page == 0) {
            opt(() -> "Language: " + Tr.name(Settings.lang), () -> { Settings.lang = Tr.next(Settings.lang); Settings.save(); Mc.setScreen(new SettingsScreen(parent)); }, "The language of Build Blueprint. Normally the same as your game.");
            opt(() -> "Quick setup...", () -> Mc.setScreen(new SetupScreen(this)), "Set everything at once: simple, the usual settings, or every helper on.");
            opt(() -> "Ghost blocks: " + Settings.ghostAlpha + "% solid", () -> Settings.ghostAlpha = next(Settings.ghostAlpha, 25, 40, 55, 70, 85), "How see-through the preview blocks are.");
            opt(() -> "Show preview: " + onOff(BuildBlueprintClient.SESSION.visible), () -> BuildBlueprintClient.SESSION.visible = !BuildBlueprintClient.SESSION.visible, "Hide or show the ghost blocks.");
            opt(() -> "Corner list: " + onOff(Settings.hudShow), () -> Settings.hudShow = !Settings.hudShow, "The list of blocks you still need, shown in a corner while you build.");
            opt(() -> "Corner: " + (Settings.hudX >= 0 ? "moved" : Settings.hudRight ? "top right" : "top left"), () -> { Settings.hudRight = !Settings.hudRight; Settings.hudX = -1; }, "Which top corner of the screen the list sits in.");
            opt(() -> "Move the list...", () -> Mc.setScreen(new HudMoveScreen(this)), "Drag the corner list anywhere on the screen, for example out from under a minimap.");
            opt(() -> "List size: " + Settings.hudScale + "%", () -> Settings.hudScale = next(Settings.hudScale, 50, 75, 100, 125, 150, 200), "Make the corner list smaller or bigger.");
            opt(() -> "Next block: " + onOff(Settings.nextHint), () -> Settings.nextHint = !Settings.nextHint, "A yellow box shows which block to place next (bottom layer first, closest first).");
            opt(() -> "Spots for held block: " + onOff(Settings.heldSpots), () -> Settings.heldSpots = !Settings.heldSpots,
                    "Holding a block lights up the spots near you that still need it (the closest 400).");
            opt(() -> "Auto next layer: " + onOff(Settings.autoLayer), () -> Settings.autoLayer = !Settings.autoLayer, "When you finish a layer, go to the next one by itself.");
            opt(() -> "Chest finder: " + onOff(Settings.chestFinder), () -> Settings.chestFinder = !Settings.chestFinder, "Green boxes on chests that hold blocks you still need. Open a chest once so the mod knows what's inside.");
            opt(() -> "Sounds: " + onOff(Settings.sounds), () -> Settings.sounds = !Settings.sounds, "A little ding when you finish a layer, and a level-up sound when the build is done.");
            opt(() -> "Auto-build speed: " + new String[]{"slow", "normal", "fast", "very fast", "max"}[Math.max(0, Math.min(4, Settings.autoSpeed))], () -> Settings.autoSpeed = (Settings.autoSpeed + 1) % 5,
                    "How fast Auto-build (Creative) places blocks. Faster can make the game - or the server - lag while it builds. Slow is kinder to small servers.");
        } else {
            opt(() -> "List shows: " + switch (Settings.matMode) { case "layer" -> "this layer"; case "all" -> "whole build"; default -> "auto"; },
                    () -> Settings.matMode = switch (Settings.matMode) { case "auto" -> "layer"; case "layer" -> "all"; default -> "auto"; },
                    "Auto: the layer you're on while building layer by layer, otherwise the whole build.");
            opt(() -> "Blocks in list: " + Settings.hudLines, () -> Settings.hudLines = next(Settings.hudLines, 3, 5, 8, 12, 16), "How many block types the corner list shows before \"+ more\".");
            opt(() -> "Short list: " + onOff(Settings.hudCompact), () -> Settings.hudCompact = !Settings.hudCompact, "The corner list without block pictures, so more fits in less room.");
            opt(() -> "Check marks: " + onOff(Settings.hudMarks), () -> Settings.hudMarks = !Settings.hudMarks, "A check mark on blocks you have enough of, so you don't have to tell red from green.");
            opt(() -> "Progress bars: " + onOff(Settings.hudBar), () -> Settings.hudBar = !Settings.hudBar, "Green bar = whole build, blue bar = the layer you're on.");
            opt(() -> "Build timer: " + onOff(Settings.hudStats), () -> Settings.hudStats = !Settings.hudStats, "How long you've been building and how many blocks a minute.");
            opt(() -> "Key hints: " + onOff(Settings.hudHints), () -> Settings.hudHints = !Settings.hudHints, "The small reminder of the keys under the corner list.");
            opt(() -> "Draw distance: " + Settings.range, () -> Settings.range = next(Settings.range, 32, 48, 64, 96, 128, 192), "How far away ghost blocks are still drawn. Lower = faster.");
            opt(() -> "Red boxes: " + onOff(Settings.redOutline), () -> Settings.redOutline = !Settings.redOutline, "Red outline on blocks that are in the way of the build, or placed the wrong way round, and the \"to fix\" count in the build menu.");
            opt(() -> "Wrong block message: " + onOff(Settings.wrongWarn), () -> Settings.wrongWarn = !Settings.wrongWarn, "Says so right after you place a different block than the build wants.");
            opt(() -> "Broken block alert: " + onOff(Settings.brokenWarn), () -> Settings.brokenWarn = !Settings.brokenWarn, "When a block of your build that was already done gets broken, say so and point the guide box at it until it's back.");
            opt(() -> "Check direction: " + onOff(Settings.checkFacing), () -> { Settings.checkFacing = !Settings.checkFacing; dev.buildblueprint.core.Orient.on = Settings.checkFacing; Materials.refresh(); },
                    "Blocks only count as done when they face the right way (stairs, slabs, logs, doors, buttons...) and have the right setting (repeater delay, comparator mode, note block pitch). A block placed the wrong way round gets a red box.");
            opt(() -> "Pick from ghost: " + onOff(Settings.ghostPick), () -> Settings.ghostPick = !Settings.ghostPick, "Middle-click a ghost block to put that block in your hand.");
            opt(() -> "Build picture: " + onOff(Settings.preview3d), () -> Settings.preview3d = !Settings.preview3d, "The picture of a build in Saved builds. Turn it off if the menu gets slow.");
            opt(() -> "Placed: start at layer 1: " + onOff(Settings.startLayer1), () -> Settings.startLayer1 = !Settings.startLayer1, "A new build shows fully built so you can move it. When you place it, it switches to layer 1 so you can start building.");
        }
    }

    @Override protected void init() {
        opts.clear();
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        if (q.isEmpty()) fill(page());
        else {   // searching: every page, by name first, then by what the setting does
            for (int p = 0; p < 4; p++) fill(p);
            List<Opt> name = new ArrayList<>(), does = new ArrayList<>();
            for (Opt o : opts) {
                String l = o.label().get(), both = l + " " + Tr.t(l), t = o.tip() + " " + Tr.t(o.tip());
                if (both.toLowerCase(java.util.Locale.ROOT).contains(q)) name.add(o); else if (t.toLowerCase(java.util.Locale.ROOT).contains(q)) does.add(o);
            }
            opts.clear(); opts.addAll(name); opts.addAll(does);
            int most = cols() * Math.max(1, (height - 44 - top()) / 20);
            while (opts.size() > most) opts.remove(opts.size() - 1);
        }
        int sw = Math.min(110, width / 4);
        search = new EditBox(font, width / 2 + (cols() == 2 ? colW() + 3 : Math.min(130, (width - 40) / 2)) - sw, 9, sw, 14, Component.literal(Tr.t("Search")));
        search.setHint(Component.literal(Tr.t("Find a setting...")));
        search.setValue(query);
        search.setResponder(t -> { if (t.equals(query)) return; query = t; Mc.setScreen(new SettingsScreen(parent)); });
        addRenderableWidget(search);
        if (!query.isEmpty()) setFocused(search);
        int cols = cols(), cw = cols == 2 ? colW() : Math.min(260, width - 40), gap = 6;
        int x0 = width / 2 - (cols * cw + (cols - 1) * gap) / 2;
        for (int i = 0; i < opts.size(); i++) {
            Opt o = opts.get(i);
            int c = i % cols, r = i / cols;
            addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, o.label().get(), cw - 8)), b -> { o.click().run(); Settings.save(); b.setMessage(Component.literal(UiKit.fit(font, o.label().get(), cw - 8))); })
                    .bounds(x0 + c * (cw + gap), top() + r * rowStep(), cw, 20).tooltip(Tooltip.create(Component.literal(Tr.t(o.tip())))).build());
        }
        // page tabs
        int tw = Math.min(90, (width - 28) / 4);
        int[] tx = UiKit.row(width / 2, 4, tw, 4);
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Basics", tw - 8)), b -> { more = false; extras = false; colors = false; query = ""; Mc.setScreen(new SettingsScreen(parent)); }).bounds(tx[0], 30, tw, 20).build()).active = more || extras || colors || !query.isEmpty();
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "More", tw - 8)), b -> { more = true; extras = false; colors = false; query = ""; Mc.setScreen(new SettingsScreen(parent)); }).bounds(tx[1], 30, tw, 20).build()).active = !more || extras || colors || !query.isEmpty();
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Extras", tw - 8)), b -> { extras = true; colors = false; query = ""; Mc.setScreen(new SettingsScreen(parent)); }).bounds(tx[2], 30, tw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("More helpers: raw materials, layer map, scaffold hints, blank world, nearby layers only, auto-swap, arrow to build, time left.")))).build()).active = !extras || colors || !query.isEmpty();
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Style", tw - 8)), b -> { colors = true; query = ""; Mc.setScreen(new SettingsScreen(parent)); }).bounds(tx[3], 30, tw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Pick the colors of the ghost blocks and the boxes the mod draws, and its sounds.")))).build()).active = !colors || !query.isEmpty();
        // bottom
        Minecraft mc = Minecraft.getInstance();
        int by = height - 26;
        int bw = Math.min(104, (width - 28) / 4);
        int[] bx = UiKit.row(width / 2, 4, bw, 4);
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Key binds...", bw - 8)), b -> Mc.setScreen(new KeyBindsScreen(this, mc.options))).bounds(bx[0], by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Change the keys (Options > Controls > Key Binds > Build Blueprint).")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "How it works", bw - 8)), b -> Mc.setScreen(new HelpScreen(this, 0))).bounds(bx[1], by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("A short guide to everything the mod does.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Report a bug", bw - 8)), b -> {
                    boolean opened = BugReport.send();
                    b.setMessage(Component.literal(UiKit.fit(font, opened ? "Page opened" : "Copied", bw - 8)));
                    reported = opened ? Tr.t("The details are filled in on the GitHub page (and copied). Add what happened, then press Create.") : Tr.t("Copied the details. Paste them at github.com/CosmicLogic0/block-blueprint/issues");
                }).bounds(bx[2], by, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("Opens a bug report on GitHub with your Minecraft version, mod version and the last problem already filled in. Nothing is sent until you press Create on the page.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Done", bw - 8)), b -> onClose()).bounds(bx[3], by, bw, 20).build());
    }

    private String reported;

    @Override public void onClose() { query = ""; Settings.save(); Mc.setScreen(parent); }
    static void testSearch(String q) { query = q; }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the settings menu", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.text(font, Tr.t(UiKit.fit(font, "Build Blueprint settings", width / 2)), width / 2 - (cols() == 2 ? colW() + 3 : Math.min(130, (width - 40) / 2)), 12, UiKit.GOLD, true);
        int cols = cols(), cw = cols == 2 ? colW() : Math.min(260, width - 40), rows = (opts.size() + cols - 1) / cols;
        int w = cols * cw + (cols - 1) * 6 + 12;
        UiKit.panel(g, width / 2 - w / 2, top() - 6, w, rows * rowStep() + 8, colors ? UiKit.CYAN : extras ? UiKit.GREEN : more ? UiKit.BLUE : UiKit.GOLD);
        drawWidgets(g, mouseX, mouseY, delta);
        if (reported != null) UiKit.center(g, font, UiKit.fit(font, reported, width - 16), width / 2, height - 40, UiKit.GREEN);
        else if (opts.isEmpty()) UiKit.center(g, font, "No setting matches your search.", width / 2, top() + 4, UiKit.MUTED);
        else UiKit.center(g, font, "Hover a button to see what it does.", width / 2, height - 40, UiKit.DIM);
    }
}
