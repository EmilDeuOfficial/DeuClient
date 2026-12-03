package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.compat.Platform;
import eu.deusmp.deucore.mixin.ContainerBoundsAccessor;
import eu.deusmp.deucore.mixin.ContainerTweakAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.MerchantResultSlot;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;

/** Gemeinsames fuer Mouse Tweaks und das Sortieren: Faecher finden und anklicken. */
final class Containers {
    private Containers() {}

    static final int LEFT = 0;
    static final int RIGHT = 1;

    /** Fach unter dem Mauszeiger (Bildschirm-Koordinaten der Oberflaeche), sonst null */
    static Slot slotAt(AbstractContainerScreen<?> screen, double mouseX, double mouseY) {
        ContainerBoundsAccessor bounds = (ContainerBoundsAccessor) screen;
        double x = mouseX - bounds.deucore$left();
        double y = mouseY - bounds.deucore$top();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive() && x >= slot.x - 1 && x < slot.x + 17 && y >= slot.y - 1 && y < slot.y + 17) return slot;
        }
        return null;
    }

    static ItemStack carried(AbstractContainerScreen<?> screen) {
        return screen.getMenu().getCarried();
    }

    static boolean isPlayerSlot(Slot slot) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && slot.container == mc.player.getInventory();
    }

    /** Im Kreativ-Inventar gehoeren nur die eigenen Faecher dazu, nicht die Item-Auswahl und der Muelleimer */
    static boolean isIgnored(AbstractContainerScreen<?> screen, Slot slot) {
        return screen instanceof CreativeModeInventoryScreen && !isPlayerSlot(slot);
    }

    /** Ergebnisfach (Werkbank, Ofen, Amboss, Steinsaege, Dorfbewohner ...) */
    static boolean isResult(Slot slot) {
        return slot instanceof ResultSlot || slot instanceof FurnaceResultSlot || slot instanceof MerchantResultSlot
                || slot.container instanceof ResultContainer;
    }

    static boolean isBundle(ItemStack stack) {
        return stack.getItem() instanceof BundleItem;
    }

    /** Gleicher Gegenstand mit gleichen Eigenschaften, oder eine Seite ist leer */
    static boolean compatible(ItemStack a, ItemStack b) {
        return a.isEmpty() || b.isEmpty() || ItemStack.isSameItemSameComponents(a, b);
    }

    /** Wie viele dieses Gegenstands das Fach hoechstens fasst */
    static int limit(Slot slot, ItemStack stack) {
        return Math.min(slot.getMaxStackSize(stack), stack.getMaxStackSize());
    }

    static void click(AbstractContainerScreen<?> screen, Slot slot, int button) {
        ((ContainerTweakAccessor) screen).deucore$click(slot, slot.index, button, ContainerInput.PICKUP);
    }

    static void shiftClick(AbstractContainerScreen<?> screen, Slot slot) {
        ((ContainerTweakAccessor) screen).deucore$click(slot, slot.index, LEFT, ContainerInput.QUICK_MOVE);
    }

    static boolean shiftDown() {
        return Platform.keyDown(InputConstants.KEY_LSHIFT) || Platform.keyDown(InputConstants.KEY_RSHIFT);
    }
}
