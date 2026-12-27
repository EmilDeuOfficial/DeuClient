package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.screen.DeuTitleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Ersetzt den Minecraft-Titelbildschirm durch das DeuClient-Hauptmenue (ab 26.x verwaltet Gui die Screens).
 * Auch setScreen(null) ohne Welt: Vanilla oeffnet dann selbst einen TitleScreen.
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen deucore$replaceTitleScreen(Screen screen) {
        Screen next = screen;
        if (DeuConfig.get().customTitleScreen
                && (screen instanceof TitleScreen || screen == null && Minecraft.getInstance().level == null)) {
            next = new DeuTitleScreen();
        }
        // Menues bekommen ihre Schrift und feinere Groesse schon vor dem Aufbau (dort werden Textbreiten gemessen)
        eu.deusmp.deucore.ClientFont.update(Minecraft.getInstance(), next);
        eu.deusmp.deucore.MenuScale.apply(Minecraft.getInstance(), next, false);
        return next;
    }
}
