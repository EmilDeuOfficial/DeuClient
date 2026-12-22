package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ServerPacks;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.screen.GoldButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zeichnet den Hintergrund aller Standard-Buttons im Deu-Stil
 * (abgerundet, flach und neutral, beim Überfahren heller; GoldButton in Akzentfarbe).
 * Die Beschriftung zeichnet Minecraft danach wie gewohnt.
 */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin extends AbstractWidget.WithInactiveMessage {
    /** weiches Aufhellen beim Ueberfahren */
    @org.spongepowered.asm.mixin.Unique
    private final eu.deusmp.deucore.screen.Ui.Anim deucore$hover = new eu.deusmp.deucore.screen.Ui.Anim();

    public AbstractButtonMixin(int x, int y, int w, int h, Component message) {
        super(x, y, w, h, message);
    }

    /** Beschriftung aller Buttons in der glatten Deu-Schrift (Inhalt bleibt unverändert) */
    @Override
    public Component getMessage() {
        Component msg = super.getMessage();
        if (!DeuConfig.get().customButtons || ServerPacks.paints("widget/button") || !net.minecraft.network.chat.FontDescription.DEFAULT.equals(msg.getStyle().getFont())
                || !eu.deusmp.deucore.ClientFont.menuFont()) return msg;
        return msg.copy().withStyle(st -> st.withFont(eu.deusmp.deucore.screen.Ui.uiFont()));
    }

    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void deucore$sprite(GuiGraphicsExtractor g, CallbackInfo ci) {
        // vom Server neu gemalte Knoepfe zeichnet das Spiel selbst
        if (!DeuConfig.get().customButtons || ServerPacks.paints("widget/button") && !(((Object) this) instanceof GoldButton)) return;
        int a = Mth.ceil(this.alpha * 255f);
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hover = this.active && this.isHoveredOrFocused();
        boolean gold = ((Object) this) instanceof GoldButton gb && gb.isGold();

        int r = Math.min(7, h / 3);
        float t = deucore$hover.to(hover);
        if (gold) {
            DeuRender.roundRect(g, x, y, w, h, r, DeuRender.argb(hover ? 0x3CEB7E : 0x27D86A, a));
        } else if (!this.active) {
            DeuRender.roundRect(g, x, y, w, h, r, DeuRender.argb(0x0C0D10, Math.min(a, 120)));
        } else {
            DeuRender.roundRect(g, x, y, w, h, r, DeuRender.lerpArgb(DeuRender.argb(0x141720, Math.min(a, 217)), DeuRender.argb(0x272D39, Math.min(a, 240)), t));
            DeuRender.roundOutline(g, x, y, w, h, r, DeuRender.argb(0xFFFFFF, Math.min(a, 0x1C)));
        }
        ci.cancel();
    }
}
