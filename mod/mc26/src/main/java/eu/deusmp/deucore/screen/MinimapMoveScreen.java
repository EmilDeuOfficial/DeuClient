package eu.deusmp.deucore.screen;

import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.Tr;
import eu.deusmp.deucore.map.Minimap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Minimap an eine beliebige Stelle ziehen. */
public class MinimapMoveScreen extends Screen {
    private final Screen parent;
    private boolean held;
    private double offsetX, offsetY;

    public MinimapMoveScreen(Screen parent) {
        super(Component.literal("Minimap verschieben"));
        this.parent = parent;
    }

    private int[] place() {
        return Minimap.bounds(this.width, this.height, Minimap.infoLines());
    }

    @Override
    protected void init() {
        addRenderableWidget(new Ui.IconButton(this.width / 2 - 62, this.height / 2 + 12, 60, 20, null, Component.literal("Fertig"),
                Ui.IconButton.Style.ACCENT, 0, b -> onClose()));
        addRenderableWidget(new Ui.IconButton(this.width / 2 + 2, this.height / 2 + 12, 60, 20, null, Component.literal("Zurücksetzen"), b -> {
            DeuConfig.get().minimapCorner = 0;
            DeuConfig.save();
        }));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0x70000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        int[] p = place();
        boolean round = DeuConfig.get().minimapShape == 1;
        Minimap.frame(g, p[0], p[1], p[2], round);
        DeuRender.roundRect(g, p[0], p[1], p[2], p[2], round ? p[2] / 2 : 3, 0x402EFF7A);
        Ui.centered(g, Tr.t("Minimap"), p[0] + p[2] / 2, p[1] + p[2] / 2 - 4, 0xFFFFFFFF);
        Ui.centered(g, Tr.t("Zieh die Minimap an die gewünschte Stelle."), this.width / 2, this.height / 2 - 6, Ui.TEXT);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        int[] p = place();
        if (e.x() < p[0] || e.x() > p[0] + p[2] || e.y() < p[1] || e.y() > p[1] + p[2]) return false;
        held = true;
        offsetX = e.x() - p[0];
        offsetY = e.y() - p[1];
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (!held) return super.mouseDragged(e, dx, dy);
        DeuConfig cfg = DeuConfig.get();
        int[] p = place();
        // Rand und Zeilen wie in Minimap.bounds
        int edge = 9, infoH = Minimap.infoHeight(Minimap.infoLines());
        cfg.minimapCorner = Minimap.FREE;
        cfg.minimapX = (float) Math.max(0, Math.min(1, (e.x() - offsetX - edge) / Math.max(1, this.width - p[2] - edge * 2)));
        cfg.minimapY = (float) Math.max(0, Math.min(1, (e.y() - offsetY - edge) / Math.max(1, this.height - p[2] - infoH - edge * 2)));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (held) DeuConfig.save();
        held = false;
        return super.mouseReleased(e);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        DeuConfig.save();
        this.minecraft.gui.setScreen(parent);
    }
}
