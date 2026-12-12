package eu.deusmp.deucore;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * Behaelter-Vorschau (wie die Mod Shulker Box Tooltip): statt der Textliste zeigt der Tooltip einer Shulkerkiste (oder
 * eines gefuellten Behaelters als Gegenstand) ihr Raster. Die Enderkiste zeigt den Stand vom letzten Oeffnen.
 */
public final class ShulkerPreview {
    private ShulkerPreview() {}

    public static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("shulkerboxtooltip");

    private static final int SLOT = 18, COLUMNS = 9;
    private static NonNullList<ItemStack> ender;

    /** merkt sich den Inhalt der Enderkiste, solange sie offen ist */
    static void tick(Minecraft mc) {
        Screen screen = mc.gui.screen();
        if (!(screen instanceof ContainerScreen chest) || !(screen.getTitle().getContents() instanceof TranslatableContents title)
                || !title.getKey().equals("container.enderchest")) return;
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        for (int i = 0; i < 27 && i < chest.getMenu().slots.size(); i++) items.set(i, chest.getMenu().slots.get(i).getItem().copy());
        ender = items;
    }

    /** ersetzt die Vorschau den Tooltip dieses Gegenstands? */
    public static boolean applies(ItemStack stack) {
        return !REPLACED && DeuConfig.get().shulkerPreview && !stack.isEmpty() && contents(stack) != null;
    }

    /** @return true, wenn die Vorschau anstelle des Tooltips gezeichnet wurde */
    public static boolean draw(GuiGraphicsExtractor g, ItemStack stack, int mouseX, int mouseY) {
        if (!applies(stack)) return false;
        NonNullList<ItemStack> items = contents(stack);
        int rows = (items.size() + COLUMNS - 1) / COLUMNS;
        int w = COLUMNS * SLOT + 10, h = rows * SLOT + 22;
        int x = mouseX + 12, y = mouseY - 14;
        if (x + w > g.guiWidth() - 4) x = mouseX - w - 12;
        x = Math.max(4, x);
        y = Math.max(4, Math.min(y, g.guiHeight() - h - 4));
        int line = 0xFF3A3F47;
        if (stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock box && box.getColor() != null) {
            line = 0xFF000000 | box.getColor().getTextureDiffuseColor();
        }
        Font font = Minecraft.getInstance().font;
        g.pose().pushMatrix();
        g.nextStratum(); // ueber Faechern und Gegenstaenden
        DeuRender.roundRect(g, x, y, w, h, 6, line);
        DeuRender.roundRect(g, x + 1, y + 1, w - 2, h - 2, 5, 0xF0121418);
        g.text(font, stack.getHoverName(), x + 7, y + 6, 0xFFE8ECEF, false);
        for (int i = 0; i < items.size(); i++) {
            int sx = x + 5 + (i % COLUMNS) * SLOT, sy = y + 17 + (i / COLUMNS) * SLOT;
            DeuRender.roundRect(g, sx + 1, sy + 1, SLOT - 2, SLOT - 2, 3, 0xFF1D2128);
            ItemStack item = items.get(i);
            if (item.isEmpty()) continue;
            g.item(item, sx + 1, sy + 1);
            g.itemDecorations(font, item, sx + 1, sy + 1);
        }
        g.pose().popMatrix();
        return true;
    }

    private static NonNullList<ItemStack> contents(ItemStack stack) {
        if (stack.is(Items.ENDER_CHEST)) return ender;
        ItemContainerContents held = stack.get(DataComponents.CONTAINER);
        if (held == null) return null;
        long count = held.nonEmptyItems().iterator().hasNext() ? 1 : 0;
        boolean shulker = stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock;
        if (count == 0 && !shulker) return null;
        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        held.copyInto(items);
        return items;
    }
}
