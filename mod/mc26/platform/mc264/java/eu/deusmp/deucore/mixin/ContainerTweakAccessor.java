package eu.deusmp.deucore.mixin;

import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.Set;

/** Ab 26.4 klickt und zieht Minecraft mit den Fach-Widgets statt mit den Faechern. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerTweakAccessor {
    @Invoker("slotClicked")
    void deucore$click(SlotWidget widget, int slotId, int button, ContainerInput input);

    @Accessor("isQuickCrafting")
    void deucore$setQuickCrafting(boolean value);

    @Accessor("skipNextRelease")
    void deucore$setSkipNextRelease(boolean value);

    @Accessor("quickCraftSlots")
    Set<SlotWidget> deucore$quickCraftSlots();

    @Invoker("getHoveredSlot")
    SlotWidget deucore$hoveredSlot();

    @Accessor("slotGroups")
    List<SlotGroup> deucore$slotGroups();
}
