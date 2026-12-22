package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;

/**
 * Menues in feinerer GUI-Groesse: Minecraft zeichnet bei "Auto" alles sehr gross (1080p: Faktor 4). Solange ein
 * Menue offen ist, gilt deshalb hoechstens ein Faktor passend zur Fensterhoehe (1080p: 2, 1440p: 3). HUD, Inventar
 * und Chat behalten die eingestellte Groesse.
 */
public final class MenuScale {
    private MenuScale() {}

    private static boolean reduced;

    private static boolean compact(Screen screen) {
        if (screen == null) return false;
        String name = screen.getClass().getName();
        // Verschieben von HUD und Minimap und die Weltkarte brauchen die echte Groesse
        if (name.endsWith("HudMoveScreen") || name.endsWith("MinimapMoveScreen") || name.endsWith("WorldMapScreen")) return false;
        return name.startsWith("eu.deusmp.deucore.screen.") || name.startsWith("de.erik.discordglass.gui.")
                || screen instanceof PauseScreen || screen instanceof OptionsScreen || screen instanceof OptionsSubScreen
                || screen instanceof SelectWorldScreen || screen instanceof JoinMultiplayerScreen;
    }

    /**
     * Vor jedem Menuewechsel (rebuild = false, das neue Menue baut sich dann gleich richtig auf) und jeden Tick
     * (rebuild = true: nach Groessenaenderungen setzt Minecraft seinen Faktor selbst).
     */
    public static void apply(Minecraft mc, Screen open, boolean rebuild) {
        boolean small = DeuConfig.get().compactMenus && compact(open);
        if (!small && !reduced) return; // nichts veraendert: die Finger davon lassen
        Window window = mc.getWindow();
        int wanted = window.calculateScale(mc.options.guiScale().get(), mc.options.forceUnicodeFont().get());
        if (small) wanted = Math.min(wanted, Math.max(2, Math.round(window.getHeight() / 520f)));
        reduced = small;
        if ((int) window.getGuiScale() == wanted) return;
        window.setGuiScale(wanted);
        if (rebuild && open != null) open.resize(window.getGuiScaledWidth(), window.getGuiScaledHeight());
    }
}
