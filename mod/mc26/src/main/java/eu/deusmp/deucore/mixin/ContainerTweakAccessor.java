package eu.deusmp.deucore.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Set;

/** Zugriff auf die Klicks im Inventar fuer Mouse Tweaks und das Sortieren. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerTweakAccessor {
    /** Derselbe Weg wie bei einem echten Klick (das Kreativ-Inventar ersetzt diese Methode) */
    @Invoker("slotClicked")
    void deucore$click(Slot slot, int slotId, int button, ContainerInput input);

    @Accessor("isQuickCrafting")
    void deucore$setQuickCrafting(boolean value);

    @Accessor("skipNextRelease")
    void deucore$setSkipNextRelease(boolean value);

    @Accessor("quickCraftSlots")
    Set<Slot> deucore$quickCraftSlots();
}
