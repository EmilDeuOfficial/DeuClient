package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ChatHeads;
import eu.deusmp.deucore.map.WaypointShare;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Setzt den Kopf des Absenders vor Chatnachrichten und macht geteilte Wegpunkte anklickbar. */
@Mixin(ChatComponent.class)
public abstract class ChatHeadsMixin {
    @ModifyVariable(method = {"addServerSystemMessage", "addPlayerMessage"}, at = @At("HEAD"), argsOnly = true)
    private Component deucore$head(Component message) {
        return ChatHeads.decorate(WaypointShare.decorate(message));
    }
}
