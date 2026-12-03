package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.InventoryTweaks;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Merkt sich das Wegwerfen, damit Inventory Tweaks dann nicht nachfuellt. */
@Mixin(LocalPlayer.class)
public abstract class DropItemMixin {
    @Inject(method = "drop", at = @At("HEAD"))
    private void deucore$dropped(boolean all, CallbackInfoReturnable<Boolean> cir) {
        InventoryTweaks.noteDrop();
    }
}
