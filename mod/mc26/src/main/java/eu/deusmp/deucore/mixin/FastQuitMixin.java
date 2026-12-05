package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.FastQuit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Schnell beenden: nicht warten, bis die Einzelspielerwelt gespeichert ist. */
@Mixin(Minecraft.class)
public abstract class FastQuitMixin {
    @Redirect(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/server/IntegratedServer;isShutdown()Z"))
    private boolean deucore$leaveAtOnce(IntegratedServer server) {
        return FastQuit.release(server);
    }
}
