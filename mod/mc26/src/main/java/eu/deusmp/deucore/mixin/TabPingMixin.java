package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.OwnPing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ping in der Tab-Liste als Zahl statt als Balken; der eigene wird alle 10 Sekunden neu gemessen. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabPingMixin {
    /** Platz rechts neben dem Namen: Minecraft rechnet 13 fuer die Balken, die Zahl braucht mehr */
    @ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 13))
    private int deucore$room(int bars) {
        return DeuConfig.get().tabPing ? 28 : bars;
    }

    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void deucore$number(GuiGraphicsExtractor g, int slotWidth, int x, int y, PlayerInfo info, CallbackInfo ci) {
        if (!DeuConfig.get().tabPing) return;
        int ms = info.getLatency();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && info.getProfile().id().equals(mc.player.getUUID())) ms = OwnPing.latency(ms);
        String text = ms < 0 ? "?" : Integer.toString(Math.min(ms, 9999));
        int color = ms < 0 ? 0xFFAAAAAA : ms < 100 ? 0xFF55FF55 : ms < 200 ? 0xFFFFFF55 : ms < 350 ? 0xFFFFAA00 : 0xFFFF5555;
        Font font = mc.font;
        g.text(font, text, x + slotWidth - font.width(text) - 1, y, color, true);
        ci.cancel();
    }
}
