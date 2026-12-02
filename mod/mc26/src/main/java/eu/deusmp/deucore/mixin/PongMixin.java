package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.OwnPing;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Antworten auf die eigene Ping-Messung abfangen. */
@Mixin(ClientPacketListener.class)
public abstract class PongMixin {
    @Inject(method = "handlePongResponse", at = @At("HEAD"), cancellable = true)
    private void deucore$ownPing(ClientboundPongResponsePacket packet, CallbackInfo ci) {
        if (OwnPing.receive(packet.time())) ci.cancel();
    }
}
