package eu.deusmp.deucore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.net.InetAddress;

/**
 * Schneller IP-Ping (wie die Mod Fast IP Ping): fuer Server, die nur mit IP-Adresse eingetragen sind, sucht Java
 * sonst erst vergeblich nach einem Namen, was Sekunden dauern kann. Ein schon bekannter Name bleibt.
 */
@Mixin(targets = "net.minecraft.client.multiplayer.resolver.ResolvedServerAddress$1")
public abstract class FastIpPingMixin {
    @Redirect(method = "getHostName", at = @At(value = "INVOKE", target = "Ljava/net/InetAddress;getHostName()Ljava/lang/String;"))
    private String deucore$noReverseLookup(InetAddress address) {
        // toString ist "name/ip" und fragt nirgends nach; ohne bekannten Namen ist der Teil davor leer
        String text = address.toString();
        String name = text.substring(0, Math.max(0, text.indexOf('/')));
        return name.isEmpty() ? address.getHostAddress() : name;
    }
}
