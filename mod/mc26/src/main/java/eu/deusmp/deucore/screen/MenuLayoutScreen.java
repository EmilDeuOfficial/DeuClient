package eu.deusmp.deucore.screen;

import eu.deusmp.deucore.DeuRender;
import eu.deusmp.deucore.MenuLayout;
import eu.deusmp.deucore.Tr;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Die Buttons eines Menues (Hauptmenue oder Pause) mit der Maus an beliebige Stellen ziehen. */
public class MenuLayoutScreen extends Screen {
    private static final class Box {
        final String key, label;
        final int w, h;
        int x, y;

        Box(String key, AbstractWidget widget) {
            this.key = key;
            String text = widget.getMessage().getString();
            this.label = text.isEmpty() ? "•" : text;
            this.w = widget.getWidth();
            this.h = widget.getHeight();
            this.x = widget.getX();
            this.y = widget.getY();
        }
    }

    private final Screen parent;
    private final String menu;
    private final List<Box> boxes = new ArrayList<>();
    private Box held;
    private double offsetX, offsetY;

    public MenuLayoutScreen(Screen parent) {
        super(Component.literal("Menü-Layout"));
        this.parent = parent;
        this.menu = MenuLayout.screenKey(parent);
        MenuLayout.widgets(parent).forEach((key, widget) -> {
            // der Knopf, der diesen Editor oeffnet, bleibt fest
            if (!key.equals("LAYOUT")) boxes.add(new Box(key, widget));
        });
    }

    @Override
    protected void init() {
        addRenderableWidget(new Ui.IconButton(this.width / 2 - 62, 4, 60, 18, null, Component.literal("Fertig"),
                Ui.IconButton.Style.ACCENT, 0, b -> onClose()));
        addRenderableWidget(new Ui.IconButton(this.width / 2 + 2, 4, 60, 18, null, Component.literal("Zurücksetzen"), b -> {
            MenuLayout.reset(menu);
            onClose(); // das Menue baut sich mit den urspruenglichen Positionen neu auf
        }));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0xD0090A0C);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        for (Box b : boxes) {
            boolean hot = b == held || (held == null && inside(b, mouseX, mouseY));
            DeuRender.roundRect(g, b.x, b.y, b.w, b.h, 4, hot ? 0xFF2F6F4A : 0xFF23262B);
            String label = Ui.width(Tr.t(b.label)) <= b.w - 4 ? Tr.t(b.label) : "•";
            Ui.centered(g, label, b.x + b.w / 2, b.y + (b.h - 8) / 2, 0xFFFFFFFF);
        }
        Ui.centered(g, Tr.t("Ziehe die Buttons dorthin, wo du sie haben willst."), this.width / 2, this.height - 12, Ui.TEXT_DIM);
    }

    private static boolean inside(Box b, double x, double y) {
        return x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        if (super.mouseClicked(e, doubleClick)) return true;
        for (int i = boxes.size() - 1; i >= 0; i--) {
            Box b = boxes.get(i);
            if (!inside(b, e.x(), e.y())) continue;
            held = b;
            offsetX = e.x() - b.x;
            offsetY = e.y() - b.y;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (held == null) return super.mouseDragged(e, dx, dy);
        // Raster von 2 Pixeln, damit sich Buttons leicht buendig setzen lassen
        held.x = Math.max(0, Math.min(this.width - held.w, (int) Math.round((e.x() - offsetX) / 2) * 2));
        held.y = Math.max(0, Math.min(this.height - held.h, (int) Math.round((e.y() - offsetY) / 2) * 2));
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (held != null) {
            MenuLayout.save(menu, held.key, (held.x + held.w / 2f) / this.width, (held.y + held.h / 2f) / this.height);
            held = null;
        }
        return super.mouseReleased(e);
    }

    @Override
    public boolean isPauseScreen() {
        return MenuLayout.screenKey(parent) != null && parent.isPauseScreen();
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(parent);
    }
}
