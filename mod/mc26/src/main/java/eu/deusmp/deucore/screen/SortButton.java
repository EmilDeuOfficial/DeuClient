package eu.deusmp.deucore.screen;

import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.InventoryTweaks;
import eu.deusmp.deucore.Tr;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Kleiner Sortier-Knopf ueber den Faechern: fortlaufend, in Spalten oder in Reihen. */
public final class SortButton extends Button {
    private static final int SIZE = 11;
    private static final int[] LAYOUTS = {InventoryTweaks.PLAIN, InventoryTweaks.COLUMNS, InventoryTweaks.ROWS};
    private static final String[] TIPS = {"Sortieren", "In Spalten sortieren", "In Reihen sortieren"};

    private final AbstractContainerScreen<?> screen;
    private final boolean own;
    private final int index;

    private SortButton(AbstractContainerScreen<?> screen, boolean own, int index) {
        super(0, 0, SIZE, SIZE, Component.literal(Tr.t(TIPS[index])),
                b -> InventoryTweaks.sort(screen, own, LAYOUTS[index]), DEFAULT_NARRATION);
        this.screen = screen;
        this.own = own;
        this.index = index;
        setTooltip(Tooltip.create(getMessage()));
        place();
    }

    /** je drei Knoepfe fuer den Behaelter und fuer das eigene Inventar, soweit sie sortiert werden koennen */
    public static List<SortButton> create(AbstractContainerScreen<?> screen) {
        List<SortButton> buttons = new ArrayList<>();
        for (boolean own : new boolean[]{false, true}) {
            if (!InventoryTweaks.hasButtons(screen, own)) continue;
            for (int i = 0; i < LAYOUTS.length; i++) buttons.add(new SortButton(screen, own, i));
        }
        return buttons;
    }

    /** das Fenster rueckt z. B. mit dem Rezeptbuch zur Seite, die Knoepfe gehen mit */
    private void place() {
        int[] corner = InventoryTweaks.corner(screen, own);
        setX(corner[0] - LAYOUTS.length * (SIZE + 1) + 1 + index * (SIZE + 1));
        setY(corner[1] - SIZE - 1);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        place();
        int x = getX(), y = getY();
        DeuRender.roundRect(g, x, y, SIZE, SIZE, 3, isHovered() ? 0xFF2A2E36 : 0xF216181D);
        int color = isHovered() ? Ui.ACCENT_HOVER : 0xFFE6E8EC;
        for (int line = 0; line < 3; line++) {
            int step = 3 + line * 2;
            switch (index) {
                case 0 -> g.fill(x + 2, y + step, x + 9 - line * 2, y + step + 1, color); // kuerzer werdende Zeilen
                case 1 -> g.fill(x + step, y + 3, x + step + 1, y + 8, color);           // Spalten
                default -> g.fill(x + 3, y + step, x + 8, y + step + 1, color);          // Reihen
            }
        }
    }
}
