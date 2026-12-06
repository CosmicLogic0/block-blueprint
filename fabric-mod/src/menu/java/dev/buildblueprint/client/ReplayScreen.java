package dev.buildblueprint.client;

import dev.buildblueprint.core.Blueprint;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Build menu > Replay: your placed build going up block by block, in the order you placed the blocks, like a timelapse.
 * Turn it, change the speed, and record your screen to share it. Blocks that were there before you started come first;
 * blocks the mod never saw you place come last, bottom layer first.
 */
public class ReplayScreen extends Screen {
    private final Screen parent;
    private final BuildPicture pic = new BuildPicture();
    private static final int[] SECONDS = {10, 20, 40, 80};
    private static int speed = 1, turn = 0, view = 0;
    private Blueprint bp, shown;
    private int[] order;
    private int at, start, shownAt = -1, ticks;
    private boolean playing = true, recordedOrder;
    private Button playBtn, speedBtn, viewBtn;

    public ReplayScreen(Screen parent) {
        super(Component.literal(Tr.t("Replay")));
        this.parent = parent;
        var s = BuildBlueprintClient.SESSION;
        bp = s.loaded() ? s.blueprint() : null;
        order = bp == null || !s.locked ? null : Replay.fullOrder(bp);
        recordedOrder = order != null;
        if (order == null && bp != null) order = Replay.layerOrder(bp);   // not placed / nothing recorded for it: layer by layer
        start = recordedOrder ? Math.min(order.length, Replay.startCount()) : 0;
        at = start;
    }

    @Override public boolean isPauseScreen() { return false; }
    String testInfo() { return (order == null ? 0 : order.length) + " blocks, from the record " + recordedOrder + ", " + Replay.recorded() + " recorded"; }

    @Override protected void init() {
        int bw = Math.min(84, (width - 40) / 6), y = height - 26;
        int[] bx = UiKit.row(width / 2, 6, bw, 4);
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Restart", bw - 8)), b -> { at = start; playing = true; labels(); }).bounds(bx[0], y, bw, 20).build());
        playBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> { if (order != null && at >= order.length) at = start; playing = !playing; labels(); }).bounds(bx[1], y, bw, 20).build());
        speedBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> { speed = (speed + 1) % SECONDS.length; labels(); }).bounds(bx[2], y, bw, 20)
                .tooltip(Tooltip.create(Component.literal(Tr.t("How long the whole replay takes.")))).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Turn", bw - 8)), b -> turn = (turn + 1) % 4).bounds(bx[3], y, bw, 20).build());
        viewBtn = addRenderableWidget(Button.builder(Component.literal(""), b -> { view = (view + 1) % 3; labels(); }).bounds(bx[4], y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(UiKit.fit(font, "Back", bw - 8)), b -> onClose()).bounds(bx[5], y, bw, 20).build());
        labels();
    }

    private void labels() {
        int bw = playBtn.getWidth() - 8;
        playBtn.setMessage(Component.literal(UiKit.fit(font, playing ? "Pause" : order != null && at >= order.length ? "Play again" : "Play", bw)));
        speedBtn.setMessage(Component.literal(UiKit.fit(font, SECONDS[speed] + " seconds", bw)));
        viewBtn.setMessage(Component.literal(UiKit.fit(font, view == 1 ? "Top" : view == 2 ? "Front" : "3D", bw)));
    }

    @Override public void tick() {
        if (order == null || !playing) return;
        int left = order.length - start;
        int step = Math.max(1, (int) Math.ceil(left / (SECONDS[speed] * 20.0)));
        at = Math.min(order.length, at + step);
        if (at >= order.length) { playing = false; labels(); }
    }

    /** The build with only the blocks placed so far (worked out at most 10 times a second: big builds stay smooth). */
    private Blueprint partial() {
        if (bp == null || order == null) return null;
        if (shown != null && (at == shownAt || (++ticks % 2 != 0 && at < order.length))) return shown;
        int[] cells = new int[bp.cells.length];
        for (int i = 0; i < at; i++) cells[order[i]] = bp.cells[order[i]];
        shown = new Blueprint(bp.name, bp.sx, bp.sy, bp.sz, bp.palette, cells);
        shownAt = at;
        return shown;
    }

    @Override public void onClose() { Mc.setScreen(parent); }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { Safe.run("the replay", () -> draw(g, mouseX, mouseY, delta)); }

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = 12, y = 26, w = width - 24, h = height - 64;
        g.fill(0, 0, width, height, 0xFF10131C);
        g.text(font, Tr.t("Replay"), x, 10, UiKit.GOLD, true);
        if (bp == null || order == null) { UiKit.center(g, font, "Load and place a build to watch its replay.", width / 2, height / 2, UiKit.MUTED); super.extractRenderState(g, mouseX, mouseY, delta); return; }
        String name = bp.name == null ? "Blueprint" : bp.name;
        g.text(font, Tr.t(UiKit.fit(font, name, w - 140)), x + 52, 10, UiKit.WHITE, true);
        g.fill(x, y, x + w, y + h, 0xFF1E4F8F);
        pic.draw(g, partial(), turn, view, 1f, 0, 0, x, y, w, h);
        // progress bar and count
        int by = y + h + 4;
        g.fill(x, by, x + w, by + 3, 0x40FFFFFF);
        g.fill(x, by, x + (int) ((long) w * at / Math.max(1, order.length)), by + 3, UiKit.GREEN);
        String count = at + " / " + order.length + " blocks";
        g.text(font, Tr.t(count), x + w - font.width(Tr.t(count)), 10, UiKit.MUTED, false);
        int rec = recordedOrder ? Replay.recorded() : 0;
        String how = rec == 0 ? "Nothing recorded for this build yet: shown layer by layer. Build it with the mod on and the replay follows you."
                : rec < order.length - start ? rec + " blocks in the order you placed them, the rest layer by layer" : rec + " blocks in the order you placed them";
        g.text(font, Tr.t(UiKit.fit(font, how, w)), x + 4, y + h - 11, 0xCCFFFFFF, false);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
}
