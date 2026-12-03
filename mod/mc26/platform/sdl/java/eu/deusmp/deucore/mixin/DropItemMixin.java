package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.InventoryTweaks;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Merkt sich das Wegwerfen, damit Inventory Tweaks dann nicht nachfuellt (ab 26.3). */
@Mixin(MultiPlayerGameMode.class)
public abstract class DropItemMixin {
    @Inject(method = "dropItem", at = @At("HEAD"))
    private void deucore$dropped(LocalPlayer player, boolean all, CallbackInfo ci) {
        InventoryTweaks.noteDrop();
    }
}
