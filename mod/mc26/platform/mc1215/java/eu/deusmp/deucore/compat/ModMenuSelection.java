package eu.deusmp.deucore.compat;

import net.minecraft.client.gui.components.AbstractSelectionList;

/** Die Liste von Mod Menu, deren Auswahl der DeuClient selbst zeichnet (bis 1.21.5). */
public final class ModMenuSelection {
    private ModMenuSelection() {}

    public static AbstractSelectionList<?> list;
}
