package dev.buildblueprint.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Calls that differ between Minecraft versions (this copy: 1.21.10). */
public final class V {
    private V() {}
    public static ResourceLocation id(String s) { return ResourceLocation.parse(s); }
    public static Block block(String id) { return BuiltInRegistries.BLOCK.getValue(id(id)); }
    public static boolean blockExists(String id) { return BuiltInRegistries.BLOCK.containsKey(id(id)); }
    public static HolderLookup<Block> blocks() { return BuiltInRegistries.BLOCK; }
    public static boolean solid(BlockState s) { return s.isSolidRender(); }
    public static int minY(Level l) { return l.getMinY(); }
    public static void chat(LocalPlayer p, Component c) { p.displayClientMessage(c, false); }
    public static int selected(Inventory inv) { return inv.getSelectedSlot(); }
    public static void select(Inventory inv, int slot) { inv.setSelectedSlot(slot); }
    public static boolean shift() { return Minecraft.getInstance().hasShiftDown(); }
    public static boolean alt() { return Minecraft.getInstance().hasAltDown(); }
    public static void tooltip(GuiGraphics g, Font f, List<? extends Component> lines, int x, int y) { g.setComponentTooltipForNextFrame(f, List.copyOf(lines), x, y); }
    public static void hudPush(GuiGraphics g, float sc) { g.pose().pushMatrix(); g.pose().scale(sc, sc); }
    public static void hudPop(GuiGraphics g) { g.pose().popMatrix(); }
    public static Screen keyBinds(Screen parent) { return new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(parent, Minecraft.getInstance().options); }
    public static double reach(Minecraft mc) { return mc.player.blockInteractionRange(); }
    public static boolean glass(Block b) { return b instanceof net.minecraft.world.level.block.TransparentBlock; }
    public static String blockId(Block b) { return BuiltInRegistries.BLOCK.getKey(b).toString(); }
    public static String itemId(net.minecraft.world.item.Item i) { return BuiltInRegistries.ITEM.getKey(i).toString(); }
    public static Iterable<Block> allBlocks() { return BuiltInRegistries.BLOCK; }
    public static Iterable<net.minecraft.world.item.Item> allItems() { return BuiltInRegistries.ITEM; }
    public static BlockState parseState(String s) throws Exception { return net.minecraft.commands.arguments.blocks.BlockStateParser.parseForBlock(blocks(), s, false).blockState(); }
    public static String stateString(BlockState s) { return net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(s); }
    public static net.minecraft.world.item.ItemStack copyN(net.minecraft.world.item.ItemStack s, int n) { return s.copyWithCount(n); }
    public static void command(LocalPlayer p, String cmd) { p.connection.sendCommand(cmd); }
    /** Draw on top of every screen, after the screen itself (the chest highlight). Fabric's screen events; Forge has a stand-in. */
    public static void onScreen(java.util.function.BiConsumer<Screen, GuiGraphics> body) {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) ->
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> body.accept(s, g)));
    }
    public static void onHud(java.util.function.Consumer<GuiGraphics> body) {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> body.accept(g));
    }
    public static int mapColor(BlockState s) { var c = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); return c == net.minecraft.world.level.material.MapColor.NONE ? 0 : c.col; }
    public static boolean replaceable(BlockState s) { return s.canBeReplaced(); }
    public static boolean hasBE(BlockState s) { return s.hasBlockEntity(); }
    private static net.minecraft.client.KeyMapping.Category category;
    public static net.minecraft.client.KeyMapping key(String id, int key) {
        if (category == null) category = net.minecraft.client.KeyMapping.Category.register(id("buildblueprint:main"));
        return new net.minecraft.client.KeyMapping(id, Mc.keyboard(), key, category);
    }
    public static boolean keyMatches(net.minecraft.client.KeyMapping k, int key, int scancode) { return k.matches(new net.minecraft.client.input.KeyEvent(key, scancode, 0)); }

    /** Blocks inside a shulker box (or another box item) you carry: they count as yours. */
    public static void containerItems(net.minecraft.world.item.ItemStack st, java.util.function.BiConsumer<String, Integer> out) {
        net.minecraft.world.item.component.ItemContainerContents c = st.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (c == null) return;
        for (net.minecraft.world.item.ItemStack in : c.nonEmptyItems()) out.accept(itemId(in.getItem()), in.getCount());
    }
    /** A sign's text, front lines then back lines; null if it isn't a sign. */
    public static String[] signLines(net.minecraft.world.level.block.entity.BlockEntity be) {
        if (!(be instanceof net.minecraft.world.level.block.entity.SignBlockEntity)) return null;
        net.minecraft.world.level.block.entity.SignBlockEntity s = (net.minecraft.world.level.block.entity.SignBlockEntity) be;
        String[] out = new String[8];
        for (int i = 0; i < 4; i++) { out[i] = s.getFrontText().getMessage(i, false).getString(); out[i + 4] = s.getBackText().getMessage(i, false).getString(); }
        return out;
    }
}
