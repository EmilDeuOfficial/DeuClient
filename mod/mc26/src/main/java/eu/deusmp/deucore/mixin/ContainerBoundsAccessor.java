package eu.deusmp.deucore.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Wo das Inventar gerade liegt (mit offenem Rezeptbuch rueckt es nach rechts). */
@Mixin(AbstractContainerScreen.class)
public interface ContainerBoundsAccessor {
    @Accessor("leftPos")
    int deucore$left();

    @Accessor("topPos")
    int deucore$top();

    @Accessor("imageWidth")
    int deucore$width();

    @Accessor("imageHeight")
    int deucore$height();
}
