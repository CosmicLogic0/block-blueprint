package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import dev.buildblueprint.core.SchemCodec;
import dev.buildblueprint.core.BlueprintCodec;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/**
 * Saved builds (Page Up when nothing is loaded): every build on this computer - pasted from the app, copied from a world,
 * or schematic files (.schem, .litematic, .nbt). Search the list, look at a build in a turnable 3D preview (or top /
 * front view), then load it into the world. Rename, delete (asks twice), copy its code or save it as a .schem file.
 */
public class SavedBuildsScreen extends BbScreen {
    private List<SavedBuilds.Entry> all, builds;   // everything / what the search shows
    private EditBox search;
    private boolean confirmDelete = false;
    private Button delBtn;
    private int sel = 0, scroll = 0;
    private int view = 0;          // 0 = 3D, 1 = top, 2 = front
    private int turn = 0;          // quarter turns of the 3D view
    private float zoom = 1f;       // multiplier on the auto-fit size
    private int panX = 0, panY = 0;
    private String msg = "", err = "";
    private boolean busy;   // downloading a pasted link
    private EditBox nameBox;
    private Button saveName, viewBtn;
    private boolean renaming = false;

    public SavedBuildsScreen() { super(Component.literal(Tr.t("Saved builds"))); }

    @Override public boolean isPauseScreen() { return false; }

    private SavedBuilds.Entry cur() { return builds.isEmpty() ? null : builds.get(Math.max(0, Math.min(sel, builds.size() - 1))); }

    // ---- layout
    private int M() { return 10; }
    private int listW() { return Math.min(170, width / 4); }
    private int T() { return 30; }
    private int B() { return height - 30; }                    // bottom of panels
    private int rowH() { return 18; }
    private int rows() { return Math.max(1, (B() - T() - 94) / rowH()); }
    private int listTop() { return T() + 20; }
    private int pvX() { return M() + listW() + 8; }
    private int pvY() { return T() + 22; }
    private int pvW() { return width - pvX() - M(); }
    private int pvH() { return B() - pvY() - 24; }

    @Override
    protected void init() {
        all = SavedBuilds.list();
        String q = search == null ? "" : search.getValue();
        search = new EditBox(font, M(), T(), listW() - 48, 16, Component.literal(Tr.t("Search")));
        search.setHint(Component.literal(Tr.t("Search...")));
        search.setValue(q);
        search.setResponder(t -> { filter(); sel = 0; scroll = 0; resetView(); });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal(Tr.t(SORTS[sortMode])), b -> { sortMode = (sortMode + 1) % SORTS.length; b.setMessage(Component.literal(Tr.t(SORTS[sortMode]))); filter(); sel = 0; scroll = 0; resetView(); })
                .bounds(M() + listW() - 44, T() - 2, 44, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Sort the list: newest first, by name (A-Z) or by kind. Starred builds always come first.")))).build());
        filter();
        if (pick != null) { for (int i = 0; i < builds.size(); i++) if (builds.get(i).file().equals(pick)) sel = i; pick = null; }
        int lx = M(), lw = listW();
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Get free builds", lw - 8)), b -> Mc.setScreen(new TemplatesScreen(this))).bounds(lx, B() - 66, lw, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Hundreds of free builds from the Minecraft community: houses, towers, ships, castles... Download one and it's in your Saved builds.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "From picture", (lw / 2 - 2) - 8)), b -> Mc.setScreen(new PictureScreen(this))).bounds(lx + lw / 2 + 2, B() - 44, lw / 2 - 2, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Turn a picture into a build: pixel art standing up, or lying flat like map art.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "+ Paste build", (lw / 2 - 2) - 8)), b -> paste()).bounds(lx, B() - 44, lw / 2 - 2, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Paste a build code (BB1:...), the app's Export lines, or a link to a schematic file. Ctrl+V works too. You can also drop schematic files on the game window.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Copy from world", lw - 8)), b -> { onClose(); Copier.start(); }).bounds(lx, B() - 22, lw, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Save a build that's already in your world: a box starts on the block you look at - make it as big as the build with the arrow keys, then press Insert.")))).build());
        boolean loaded = BuildBlueprintClient.SESSION.loaded();
        if (loaded) addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Current build", (lw / 2 - 2) - 8)), b -> MenuModule.openMaterials()).bounds(lx, B() + 4, lw / 2 - 2, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Back to the build you have loaded (materials list).")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Settings", (loaded ? lw / 2 - 2 : lw) - 8)), b -> MenuModule.openSettings(this)).bounds(loaded ? lx + lw / 2 + 2 : lx, B() + 4, loaded ? lw / 2 - 2 : lw, 20).build());
        // preview toolbar
        int x = pvX(), y = T();
        viewBtn = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, viewName(), 70 - 8)), b -> { view = (view + 1) % 3; panX = panY = 0; b.setMessage(Component.literal(Tr.t(viewName()))); }).bounds(x, y, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal(Tr.t("⟲")), b -> turn = (turn + 3) % 4).bounds(x + 74, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(Tr.t("⟳")), b -> turn = (turn + 1) % 4).bounds(x + 96, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("\u2605"), b -> star()).bounds(x + 156, y, 20, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Star this build: starred builds stay at the top of the list.")))).build());
        addRenderableWidget(Button.builder(Component.literal(Tr.t("Fit")), b -> { zoom = 1f; panX = panY = 0; }).bounds(x + 122, y, 30, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Show the whole build again (scroll to zoom, drag to move).")))).build());
        if (pvW() >= 240) addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Blocks", 46)), b -> needs()).bounds(x + 180, y, 54, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("The blocks this build needs and how many you already have, before you load it.")))).build());
        if (pvW() >= 300) addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Folder", 46)), b -> {
                    boolean ok = SavedBuilds.openFolder();
                    msg = ok ? "Put .schem, .litematic or .nbt files in this folder and they show up here." : ""; err = ok ? "" : "Couldn't open it. The folder is " + SavedBuilds.dir();
                }).bounds(x + 238, y, 54, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Open the folder with your builds. Schematic files you put there (.schem, .litematic, .nbt) show up in this list.")))).build());
        // actions under the preview
        int ay = B() + 4;
        // five actions share the width under the preview; short labels when the window is small
        int aw = Math.min(100, (pvW() - 16) / 5), lw0 = Math.min(120, aw + 20);
        aw = Math.min(aw, (pvW() - lw0 - 16) / 4);
        boolean shortL = aw < 74;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, shortL ? "Load" : "Load into world", lw0 - 8)), b -> loadSel()).bounds(x, ay, lw0, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Show this build in front of you as ghost blocks (double-click or Enter does the same).")))).build());
        int ax = x + lw0 + 4;
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Rename", aw - 8)), b -> startRename()).bounds(ax, ay, aw, 20).build());
        delBtn = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Delete", aw - 8)), b -> deleteSel()).bounds(ax + (aw + 4), ay, aw, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Delete this build from this computer. Click twice to be sure.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, shortL ? "Code" : "Copy code", aw - 8)), b -> copyCode()).bounds(ax + 2 * (aw + 4), ay, aw, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Puts this build's BB1: code on your clipboard, to import in the Block Blueprint app or send to a friend.")))).build());
        saveBtn = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, saveLabel(shortL), aw - 22)), b -> exportSchem()).bounds(ax + 3 * (aw + 4), ay, aw - 16, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Save this build as a file (BlockBlueprint/schematics in your user folder): .schem for WorldEdit, .litematic for Litematica, .nbt for structure blocks. The small button next to it picks which.")))).build());
        final boolean sl = shortL; final int saw = aw;
        addRenderableWidget(Button.builder(Component.literal("\u21C4"), b -> { saveFmt = (saveFmt + 1) % SchemCodec.SAVE_FORMATS.length; saveBtn.setMessage(Component.literal(UiKit.fit(font, saveLabel(sl), saw - 22))); })
                .bounds(ax + 3 * (aw + 4) + aw - 14, ay, 14, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(Tr.t("Switch the file type: .schem, .litematic or .nbt")))).build());
        nameBox = new EditBox(font, x + 2, B() - 20, Math.min(220, pvW() - 80), 16, Component.literal(Tr.t("Name")));
        nameBox.setMaxLength(40); Mc.show(nameBox, false);
        addRenderableWidget(nameBox);
        saveName = addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Save", 60 - 8)), b -> finishRename()).bounds(x + Math.min(224, pvW() - 76), B() - 22, 60, 20).build());
        Mc.show(saveName, false);
    }
    private int ticks = 0;
    /** Builds sent from the desktop app show up without reopening the menu. */
    @Override public void tick() {
        if (++ticks % 40 != 0 || renaming) return;
        List<SavedBuilds.Entry> now = SavedBuilds.list();
        if (now.size() != all.size() || (!now.isEmpty() && !now.get(0).file().equals(all.get(0).file()))) {
            boolean added = now.size() > all.size();
            all = now; filter();
            if (added && !builds.isEmpty()) { sel = 0; scroll = 0; resetView(); msg = "New build arrived: \"" + builds.get(0).name() + "\""; err = ""; }
            else sel = Math.min(sel, Math.max(0, builds.size() - 1));
        }
    }
    /** The list shows builds whose name contains what's typed in the search box. */
    private void filter() {
        String q = search == null ? "" : search.getValue().trim().toLowerCase(java.util.Locale.ROOT);
        builds = new java.util.ArrayList<>();
        for (SavedBuilds.Entry e : all) if (q.isEmpty() || e.name().toLowerCase(java.util.Locale.ROOT).contains(q)) builds.add(e);
        favs = SavedBuilds.favorites();
        java.util.Comparator<SavedBuilds.Entry> order = sortMode == 1 ? java.util.Comparator.comparing((SavedBuilds.Entry e) -> e.name().toLowerCase(java.util.Locale.ROOT))
                : sortMode == 2 ? java.util.Comparator.comparing((SavedBuilds.Entry e) -> kind(e)).thenComparing((SavedBuilds.Entry e) -> e.name().toLowerCase(java.util.Locale.ROOT))
                : java.util.Comparator.comparingLong((SavedBuilds.Entry e) -> -e.modified());
        java.util.Collections.sort(builds, java.util.Comparator.comparing((SavedBuilds.Entry e) -> !favs.contains(e.file())).thenComparing(order));
        confirmDelete = false;
    }

    private static final String[] SORTS = {"New", "A-Z", "Kind"};
    private static int sortMode = 0;
    private java.util.Set<String> favs = new java.util.HashSet<>();

    /** Stars / unstars the selected build. */
    private void star() {
        SavedBuilds.Entry e = cur();
        if (e == null) return;
        boolean on = SavedBuilds.toggleFavorite(e);
        String file = e.file();
        filter();
        for (int i = 0; i < builds.size(); i++) if (builds.get(i).file().equals(file)) { sel = i; break; }
        scroll = Math.max(0, Math.min(scroll, sel));
        if (sel >= scroll + rows()) scroll = sel - rows() + 1;
        msg = on ? "Starred \"" + e.name() + "\": it stays at the top." : "Unstarred \"" + e.name() + "\"."; err = "";
    }
    private static String kind(SavedBuilds.Entry e) {
        if (!SavedBuilds.isFile(e)) return "";
        String f = e.file();
        if (f.endsWith(".nbt") && f.contains(" - by ")) return "free build";   // downloaded with Get free builds
        return f.substring(f.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
    }
    private String viewName() { return view == 0 ? "View: 3D" : view == 1 ? "View: Top" : "View: Front"; }

    // ---- actions
    private void paste() {
        err = ""; msg = "";
        try {
            String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (clip != null && clip.trim().matches("(?i)https?://\\S+")) { download(clip.trim()); return; }   // a link to a build file
            int[] coop = CoopScreen.parseHeader(clip);
            String data = SavedBuilds.parsePasted(clip);
            if (coop != null) { CoopScreen.joinCoop(clip); return; }   // a friend's co-op code: their exact spot, placed
            for (int i = 0; i < builds.size(); i++) if (builds.get(i).data().equals(data)) { sel = i; msg = "You already saved this build."; return; }
            Blueprint bp = BlueprintCodec.decode(data);
            SavedBuilds.save(bp.name == null || bp.name.isBlank() ? "My build" : bp.name, data);
            if (search != null) search.setValue("");
            all = SavedBuilds.list(); filter(); sel = 0; scroll = 0; resetView();
            msg = "Saved \"" + builds.get(0).name() + "\" on this computer.";
        } catch (Exception e) { err = e.getMessage() == null ? "Could not read the clipboard." : e.getMessage(); }
    }
    /** A pasted link to a schematic file: download it (only when the player pastes it) and add it to Saved builds. */
    private void download(String url) {
        if (busy) return;
        busy = true; msg = "Downloading the build..."; err = "";
        Thread th = new Thread(() -> {
            String m = null, e2 = null;
            try {
                byte[] data = TemplatesScreen.fetchOne(url);
                if (dev.buildblueprint.core.PictureBuild.isPictureFile(url) || isPicture(data)) {   // a picture: make a build from it
                    Minecraft.getInstance().execute(() -> { busy = false; msg = ""; Mc.setScreen(new PictureScreen(this, url, data)); });
                    return;
                }
                String name = url.replaceAll("[?#].*$", "");
                name = name.substring(name.lastIndexOf('/') + 1);
                m = "Saved \"" + SavedBuilds.importFile(java.net.URLDecoder.decode(name, "UTF-8"), data) + "\" on this computer.";
            } catch (Exception ex) {
                e2 = ex.getMessage() == null || ex.getMessage().startsWith("HTTP") || ex.getMessage().equals("too big")
                        ? "Couldn't download that link" + (ex.getMessage() == null ? "." : " (" + ex.getMessage() + ").") : ex.getMessage();
            }
            final String fm = m, fe = e2;
            Minecraft.getInstance().execute(() -> { busy = false; msg = fm == null ? "" : fm; err = fe == null ? "" : fe; if (fm != null) refreshList(); });
        }, "Build Blueprint download");
        th.setDaemon(true);
        th.start();
    }

    /** Files dropped on the game window: schematics are added to Saved builds. */
    // no @Override: Minecraft 1.15 has no file dropping (there it is simply never called)
    public void onFilesDrop(List<java.nio.file.Path> paths) {
        int ok = 0; String last = null, bad = null;
        for (java.nio.file.Path p : paths) {
            if (dev.buildblueprint.core.PictureBuild.isPictureFile(p.getFileName().toString())) {   // a picture: make a build from it
                try { Mc.setScreen(new PictureScreen(this, p.getFileName().toString(), java.nio.file.Files.readAllBytes(p))); return; }
                catch (Exception ex) { bad = p.getFileName() + ": " + "couldn't read it."; continue; }
            }
            try {
                if (java.nio.file.Files.size(p) > 200_000_000L) { bad = p.getFileName() + " is too big."; continue; }
                last = SavedBuilds.importFile(p.getFileName().toString(), java.nio.file.Files.readAllBytes(p)); ok++;
            } catch (Exception ex) { bad = p.getFileName() + ": " + (ex.getMessage() == null ? "couldn't read it." : ex.getMessage()); }
        }
        msg = ok == 1 ? "Saved \"" + last + "\" on this computer." : ok > 1 ? "Saved " + ok + " builds on this computer." : "";
        err = bad == null ? "" : bad;
        if (ok > 0) refreshList();
    }

    /** PNG, JPG, GIF or BMP by its first bytes (links often have no file name). */
    private static boolean isPicture(byte[] d) {
        if (d == null || d.length < 4) return false;
        int a = d[0] & 255, b = d[1] & 255;
        return (a == 0x89 && b == 'P') || (a == 0xFF && b == 0xD8) || (a == 'G' && b == 'I') || (a == 'B' && b == 'M');
    }

    private void refreshList() {
        if (search != null) search.setValue("");
        all = SavedBuilds.list(); filter(); sel = 0; scroll = 0; resetView();
    }

    private void copyCode() {
        SavedBuilds.Entry e = cur(); if (e == null) return;
        try {
            Blueprint bp = SavedBuilds.blueprint(e);
            Blueprint named = new Blueprint(e.name(), bp.sx, bp.sy, bp.sz, bp.palette, bp.cells);
            Minecraft.getInstance().keyboardHandler.setClipboard(Copier.appCode(named));
            msg = "Code for \"" + e.name() + "\" copied - paste it in the app (Templates > Import code)."; err = "";
        } catch (Exception ex) { err = ex.getMessage(); }
    }
    private static int saveFmt = 0;
    private Button saveBtn;
    private static String saveLabel(boolean shortL) { String f = "." + SchemCodec.SAVE_FORMATS[saveFmt]; return shortL ? f : "Save " + f; }
    private void exportSchem() {
        SavedBuilds.Entry e = cur(); if (e == null) return;
        try {
            Blueprint bp = SavedBuilds.blueprint(e);
            String fmt = SchemCodec.SAVE_FORMATS[saveFmt];
            java.nio.file.Path p = SavedBuilds.export(new Blueprint(e.name(), bp.sx, bp.sy, bp.sz, bp.palette, bp.cells, bp.entities, bp.details), fmt);
            msg = "Saved " + p.getFileName() + " in BlockBlueprint/schematics (your user folder)."; err = "";
        } catch (Exception ex) { err = "Couldn't save the file: " + ex.getMessage(); }
    }
    /** Select a build by file name (used after copying one from the world). */
    public SavedBuildsScreen select(String file) { this.pick = file; return this; }
    private String pick;
    private void resetView() { zoom = 1f; panX = panY = 0; confirmDelete = false; if (delBtn != null) delBtn.setMessage(Component.literal(Tr.t("Delete"))); }
    /** Move the selection (arrow keys), keeping it visible in the list. */
    private void select(int i) {
        if (builds.isEmpty()) return;
        sel = Math.max(0, Math.min(builds.size() - 1, i)); resetView();
        if (sel < scroll) scroll = sel; else if (sel >= scroll + rows()) scroll = sel - rows() + 1;
    }
    private void loadSel() {
        SavedBuilds.Entry e = cur(); if (e == null || !PlayerInfo.inWorld()) return;
        try {
            Blueprint bp = SavedBuilds.blueprint(e);
            if (!SessionStore.makeRoom()) return;
            BuildBlueprintClient.SESSION.load(bp, PlayerInfo.x(), PlayerInfo.y(), PlayerInfo.z(), PlayerInfo.yaw());
            Materials.refresh();
            Chat.ok("Loaded \"" + e.name() + "\" in front of you, fully built. Arrows move it (Shift = 5 blocks), Page Down turns it, Delete places it.");
            onClose();
        } catch (Exception ex) { err = ex.getMessage(); }
    }
    private void needs() {
        SavedBuilds.Entry e = cur(); if (e == null) return;
        pick = e.file();
        try { Mc.setScreen(new NeedScreen(this, e.name(), SavedBuilds.blueprint(e))); } catch (Exception ex) { err = ex.getMessage(); }
    }
    private void startRename() {
        SavedBuilds.Entry e = cur(); if (e == null) return;
        renaming = true; Mc.show(nameBox, true); Mc.show(saveName, true); nameBox.setValue(e.name()); setFocused(nameBox);
    }
    private void finishRename() {
        SavedBuilds.Entry e = cur(); if (e == null || !renaming) return;
        String n = nameBox.getValue().trim(); if (n.isEmpty()) return;
        try { SavedBuilds.rename(e, n); all = SavedBuilds.list(); filter(); msg = "Renamed to \"" + n + "\"."; err = ""; } catch (Exception ex) { err = ex.getMessage(); }
        renaming = false; Mc.show(nameBox, false); Mc.show(saveName, false);
    }
    private void deleteSel() {
        SavedBuilds.Entry e = cur(); if (e == null) return;
        if (!confirmDelete) { confirmDelete = true; delBtn.setMessage(Component.literal(Tr.t("Sure?"))); msg = "Click Delete again to delete \"" + e.name() + "\"."; err = ""; return; }
        try { SavedBuilds.delete(e); all = SavedBuilds.list(); filter(); sel = Math.max(0, sel - 1); resetView(); msg = "Deleted \"" + e.name() + "\"."; err = ""; } catch (Exception ex) { err = ex.getMessage(); }
        confirmDelete = false; delBtn.setMessage(Component.literal(Tr.t("Delete")));
    }

    // ---- input
    @Override public boolean keyPressed(KeyEvent e) {
        if (renaming) { if (e.key() == 257 || e.key() == 335) { finishRename(); return true; } if (e.key() == 256) { renaming = false; Mc.show(nameBox, false); Mc.show(saveName, false); return true; } return super.keyPressed(e); }
        if (search != null && search.isFocused()) return super.keyPressed(e);   // typing in the search box
        if (Modules.menuKey != null && Modules.menuKey.matches(e)) { onClose(); return true; }
        if (e.hasControlDown() && e.key() == 86) { paste(); return true; }   // Ctrl+V
        if (e.key() == 265) { select(sel - 1); return true; }   // up
        if (e.key() == 264) { select(sel + 1); return true; }   // down
        if ((e.key() == 257 || e.key() == 335) && cur() != null) { loadSel(); return true; }   // Enter loads it
        return super.keyPressed(e);
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (super.mouseClicked(e, dbl)) return true;
        double mx = e.x(), my = e.y();
        if (mx >= M() && mx < M() + listW() && my >= listTop() && my < listTop() + rows() * rowH()) {
            int i = scroll + (int) ((my - listTop()) / rowH());
            if (i < builds.size()) { if (i != sel) resetView(); sel = i; if (dbl) loadSel(); }
            return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (e.x() >= pvX() && e.y() >= pvY() && e.x() < pvX() + pvW() && e.y() < pvY() + pvH()) { panX += (int) dx; panY += (int) dy; return true; }
        return super.mouseDragged(e, dx, dy);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (x < pvX()) scroll = Math.max(0, Math.min(Math.max(0, builds.size() - rows()), scroll - (int) Math.signum(dy)));
        else zoom = Math.max(0.25f, Math.min(8f, dy > 0 ? zoom * 1.15f : zoom / 1.15f));
        return true;
    }

    // ---- preview
    private final BuildPicture pic = new BuildPicture();
    private Blueprint countBp; private int countN;
    static String bench(Blueprint bp) { return BuildPicture.bench(bp); }
    private void drawPreview(GuiGraphicsExtractor g, Blueprint bp) {
        int px = pvX(), py = pvY(), pw = pvW(), ph = pvH();
        if (pw <= 0 || ph <= 0) return;
        if (!Settings.preview3d) { UiKit.center(g, font, "Build picture is off (Settings > More)", px + pw / 2, py + ph / 2 - 4, UiKit.MUTED); return; }
        pic.draw(g, bp, turn, view, zoom, panX, panY, px, py, pw, ph);
    }

    @Override
    protected void drawScreen(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the saved builds menu", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int lx = M(), lw = listW(), t = T();
        g.text(font, Tr.t("Saved builds"), lx, 10, UiKit.GOLD, true);
        String count = builds.size() == all.size() ? all.size() + " saved" : builds.size() + " of " + all.size();
        g.text(font, Tr.t(count), lx + lw - font.width(Tr.t(count)), 10, UiKit.MUTED, false);
        String hint = "Double-click or Enter loads a build";
        if (pvX() + 160 < width - font.width(Tr.t(hint)) - M()) g.text(font, Tr.t(hint), width - font.width(Tr.t(hint)) - M(), 10, UiKit.DIM, false);
        // list panel
        UiKit.panel(g, lx - 2, listTop() - 2, lw + 4, B() - 48 - listTop() + 2, UiKit.GOLD);
        for (int i = 0; i < rows(); i++) {
            int idx = scroll + i, y = listTop() + i * rowH();
            if (idx >= builds.size()) break;
            boolean hov = mouseX >= lx && mouseX < lx + lw && mouseY >= y && mouseY < y + rowH();
            if (idx == sel) g.fill(lx, y, lx + lw, y + rowH() - 1, 0xFF3A4A8A);
            else if (hov) g.fill(lx, y, lx + lw, y + rowH() - 1, 0x40FFFFFF);
            String k = kind(builds.get(idx));
            int kw = k.isEmpty() ? 0 : font.width(Tr.t(k)) + 6;
            boolean fav = favs.contains(builds.get(idx).file());
            String n = (fav ? "\u2605 " : "") + UiKit.fit(font, builds.get(idx).name(), lw - 10 - kw - (fav ? 10 : 0) - (ProgressLog.of(builds.get(idx).name()).isEmpty() ? 0 : 26));
            g.text(font, Tr.t(n), lx + 5, y + 5, idx == sel ? 0xFFFFFFFF : 0xFFCCCCCC, true);
            if (!k.isEmpty()) g.text(font, Tr.t(k), lx + lw - font.width(Tr.t(k)) - 3, y + 5, 0xFF7FC8FF, false);
            java.util.List<ProgressLog.Row> pr = ProgressLog.of(builds.get(idx).name());
            if (!pr.isEmpty()) { String pc = pr.get(0).percent >= 100 ? "\u2714" : pr.get(0).percent + "%"; g.text(font, pc, lx + lw - kw - font.width(pc) - 4, y + 5, pr.get(0).percent >= 100 ? 0xFF7CFF7C : 0xFFFFE27A, false); }
        }
        if (builds.isEmpty()) {
            String[] help = !all.isEmpty() ? new String[]{"No build matches", "your search."}
                    : new String[]{"No saved builds yet.", "", "From the app: copy a", "build code, then press", "+ Paste build.", "", "From your world: press", "Copy from world.", "", "Schematic files: drop", "them on this window, or", "paste a link to one.", "(.schem .litematic .nbt", ".schematic .mcstructure)"};
            for (int i = 0; i < help.length; i++) g.text(font, Tr.t(help[i]), lx + 5, listTop() + 4 + i * 11, 0xFFAAAAAA, false);
        }
        // preview panel
        g.fill(pvX() - 2, pvY() - 2, pvX() + pvW() + 2, pvY() + pvH() + 2, 0xFF000000);
        g.fill(pvX(), pvY(), pvX() + pvW(), pvY() + pvH(), 0xFF1E4F8F);
        for (int gx = pvX(); gx < pvX() + pvW(); gx += 16) g.fill(gx, pvY(), gx + 1, pvY() + pvH(), 0x18FFFFFF);
        for (int gy = pvY(); gy < pvY() + pvH(); gy += 16) g.fill(pvX(), gy, pvX() + pvW(), gy + 1, 0x18FFFFFF);
        SavedBuilds.Entry e = cur();
        if (e != null) {
            try {
                Blueprint bp = SavedBuilds.blueprint(e);
                drawPreview(g, bp);
                if (!renaming) {
                    g.text(font, Tr.t(e.name()), pvX() + 2, B() - 18, 0xFFFFFFFF, true);
                    if (bp != countBp) { countBp = bp; countN = bp.blockCount(); }
                    String info = bp.sx + " x " + bp.sy + " x " + bp.sz + " · " + countN + " blocks · " + bp.sy + " layers";
                    g.text(font, Tr.t(info), pvX() + pvW() - font.width(Tr.t(info)), B() - 18, 0xFFAAAAAA, true);
                }
                g.text(font, Tr.t("drag to move · scroll to zoom"), pvX() + 4, pvY() + pvH() - 11, 0x99FFFFFF, false);
                java.util.List<ProgressLog.Row> prog = ProgressLog.of(e.name());   // how far along it is, in each world it was started in
                for (int pi = 0; pi < prog.size() && pi < 3; pi++) {
                    ProgressLog.Row r = prog.get(pi);
                    String pl = (r.percent >= 100 ? "Finished" : r.percent + "% done") + " in " + ProgressLog.worldName(r.world) + " · " + Stats.time(r.ms) + " building";
                    g.text(font, UiKit.fit(font, pl, pvW() - 12), pvX() + 6, pvY() + 6 + pi * 11, r.percent >= 100 ? 0xFF7CFF7C : 0xFFFFE27A, true);
                }
            } catch (Exception ex) { g.text(font, Tr.t("Can't read this build: " + ex.getMessage()), pvX() + 6, pvY() + 6, 0xFFFF5555, true); }
        } else g.text(font, Tr.t("Paste a build to see it here"), pvX() + pvW() / 2 - 70, pvY() + pvH() / 2, 0xFFDDDDDD, true);

        drawWidgets(g, mouseX, mouseY, delta);
        String line = !err.isEmpty() ? err : msg;
        if (!line.isEmpty()) g.text(font, Tr.t(line), width / 2 - font.width(Tr.t(line)) / 2, height - 10 - 0, !err.isEmpty() ? 0xFFFF5555 : 0xFF55FF55, true);
    }
}
