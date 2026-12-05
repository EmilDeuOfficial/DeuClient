package eu.deusmp.deucore.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Mehr Chatverlauf (wie die Mod More Chat History): 16384 statt 100 Zeilen. */
@Mixin(ChatComponent.class)
public abstract class ChatHistoryMixin {
    @ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue", "addRecentChat"}, constant = @Constant(intValue = 100), require = 2)
    private int deucore$keepMore(int limit) {
        return 16384;
    }
}
