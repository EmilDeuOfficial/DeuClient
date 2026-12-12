package eu.deusmp.deucore.compat;

import eu.deusmp.deucore.mixin.ContainerTweakAccessor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/** Sucht das Widget zu einem Fach (null: Minecraft nimmt dann nur die Fachnummer). */
public final class SlotWidgets {
    private SlotWidgets() {}

    public static SlotWidget of(AbstractContainerScreen<?> screen, Slot slot) {
        for (SlotGroup group : ((ContainerTweakAccessor) screen).deucore$slotGroups()) {
            for (SlotWidget widget : group.children()) {
                if (widget.slot() == slot) return widget;
            }
        }
        return null;
    }
}
