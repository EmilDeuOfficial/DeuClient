package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.FastQuit;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Eine Welt, die noch im Hintergrund gespeichert wird, erst danach wieder anfassen. */
@Mixin(LevelStorageSource.class)
public abstract class FastQuitStorageMixin {
    @Inject(method = {"createAccess", "validateAndCreateAccess"}, at = @At("HEAD"))
    private void deucore$afterSaving(String world, CallbackInfoReturnable<LevelStorageSource.LevelStorageAccess> cir) {
        FastQuit.await(world);
    }
}
