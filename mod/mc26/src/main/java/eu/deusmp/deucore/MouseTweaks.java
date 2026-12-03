package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.mixin.ContainerTweakAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Mouse Tweaks: mehr Maus im Inventar. Eigene Umsetzung mit demselben Verhalten wie die gleichnamige Mod von
 * YaLTeR - Ziehen mit der rechten Taste legt in jedes Fach eins, Ziehen mit der linken Taste sammelt ein oder
 * verschiebt, das Mausrad bewegt einzelne Gegenstaende zwischen den beiden Inventaren.
 */
public final class MouseTweaks {
    private MouseTweaks() {}

    /** Ist die originale Mod installiert, uebernimmt sie alles */
    public static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("mousetweaks");

    public static final String[] SEARCH_ORDER = {"Von vorne", "Von hinten"};
    public static final String[] DIRECTION = {"Normal", "Umgekehrt", "Nach Lage"};
    public static final String[] SCALING = {"Wie das Mausrad", "Immer eins"};

    private static Screen screen;
    private static Slot oldSlot;
    private static Slot firstSlot;
    private static boolean rightDrag;
    private static boolean rightDragStarted;
    private static boolean leftDrag;
    private static double scrollRest;

    private static boolean active() {
        return !REPLACED && DeuConfig.get().mouseTweaks;
    }

    private static void follow(Screen current) {
        if (screen == current) return;
        screen = current;
        oldSlot = firstSlot = null;
        rightDrag = rightDragStarted = leftDrag = false;
        scrollRest = 0;
    }

    /* ---------------- Klicken und Ziehen ---------------- */

    /** vor dem Klick von Minecraft */
    public static void pressed(AbstractContainerScreen<?> s, double x, double y, int button) {
        follow(s);
        if (!active()) return;
        Slot slot = Containers.slotAt(s, x, y);
        oldSlot = slot;
        ItemStack carried = Containers.carried(s);
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            leftDrag = carried.isEmpty();
        } else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            rightDrag = DeuConfig.get().mtRight && !carried.isEmpty();
            rightDragStarted = false;
            firstSlot = slot;
        }
    }

    /** vor dem Ziehen von Minecraft; true: Minecraft soll das Ziehen nicht verarbeiten */
    public static boolean dragged(AbstractContainerScreen<?> s, double x, double y, int button) {
        follow(s);
        if (!active()) return false;
        Slot slot = Containers.slotAt(s, x, y);
        if (rightDrag && button == InputConstants.MOUSE_BUTTON_RIGHT) {
            if (slot != oldSlot) {
                if (!rightDragStarted) {
                    // ab jetzt verteilt nicht mehr Minecraft, sondern jedes beruehrte Fach bekommt sofort eins
                    rightDragStarted = true;
                    ContainerTweakAccessor access = (ContainerTweakAccessor) s;
                    access.deucore$setQuickCrafting(false);
                    access.deucore$quickCraftSlots().clear();
                    access.deucore$setSkipNextRelease(true);
                    placeOne(s, firstSlot);
                }
                oldSlot = slot;
                placeOne(s, slot);
            }
            return rightDragStarted;
        }
        if (leftDrag && button == InputConstants.MOUSE_BUTTON_LEFT && slot != oldSlot) {
            oldSlot = slot;
            if (slot != null && slot.hasItem() && !Containers.isIgnored(s, slot)) sweep(s, slot);
        }
        return false;
    }

    public static void released(AbstractContainerScreen<?> s, int button) {
        follow(s);
        if (button == InputConstants.MOUSE_BUTTON_LEFT) leftDrag = false;
        else if (button == InputConstants.MOUSE_BUTTON_RIGHT) rightDrag = rightDragStarted = false;
    }

    /** rechte Taste: ein Gegenstand vom Mauszeiger in dieses Fach */
    private static void placeOne(AbstractContainerScreen<?> s, Slot slot) {
        if (slot == null || Containers.isIgnored(s, slot) || Containers.isResult(slot)) return;
        ItemStack carried = Containers.carried(s);
        if (carried.isEmpty()) return;
        if (!Containers.isBundle(carried)) {
            ItemStack there = slot.getItem();
            if (there.isEmpty()) {
                if (!slot.mayPlace(carried)) return;
            } else if (!Containers.compatible(carried, there) || there.getCount() >= Containers.limit(slot, there)) {
                return;
            }
        }
        Containers.click(s, slot, Containers.RIGHT);
    }

    /** linke Taste: mit Gegenstand gleiche einsammeln bzw. verschieben, ohne Gegenstand mit Shift verschieben */
    private static void sweep(AbstractContainerScreen<?> s, Slot slot) {
        ItemStack carried = Containers.carried(s);
        boolean shift = Containers.shiftDown();
        if (carried.isEmpty()) {
            if (DeuConfig.get().mtShift && shift) Containers.shiftClick(s, slot);
            return;
        }
        if (!DeuConfig.get().mtLeft) return;
        ItemStack there = slot.getItem();
        if (!Containers.compatible(carried, there)) return;
        if (shift) {
            Containers.shiftClick(s, slot);
        } else if (carried.getCount() + there.getCount() <= carried.getMaxStackSize()) {
            // ablegen (vereinigt beide Stapel) und gleich wieder aufnehmen
            Containers.click(s, slot, Containers.LEFT);
            if (!Containers.isResult(slot)) Containers.click(s, slot, Containers.LEFT);
        }
    }

    /* ---------------- Mausrad ---------------- */

    /** aus MouseHandlerMixin; true: das Mausrad ist verbraucht */
    public static boolean scroll(double wheel) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> s) || mc.player == null) return false;
        follow(s);
        DeuConfig cfg = DeuConfig.get();
        if (!active() || !cfg.mtWheel || wheel == 0) return false;
        double x = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / Math.max(1, mc.getWindow().getScreenWidth());
        double y = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / Math.max(1, mc.getWindow().getScreenHeight());
        Slot slot = Containers.slotAt(s, x, y);
        if (slot == null || Containers.isIgnored(s, slot)) return false;
        // ueber einem Beutel waehlt das Mausrad seinen Inhalt
        if (Containers.isBundle(slot.getItem()) && Containers.carried(s).isEmpty()) return false;

        double delta = (mc.options.discreteMouseScroll().get() ? Math.signum(wheel) : wheel) * mc.options.mouseWheelSensitivity().get();
        if (cfg.mtScaling == 1) delta = Math.signum(delta);
        if (scrollRest != 0 && Math.signum(delta) != Math.signum(scrollRest)) scrollRest = 0;
        scrollRest += delta;
        int steps = (int) scrollRest;
        scrollRest -= steps;
        if (steps != 0) move(s, slot, steps);
        return true;
    }

    private static void move(AbstractContainerScreen<?> s, Slot slot, int steps) {
        ItemStack stack = slot.getItem().copy();
        if (stack.isEmpty()) return;
        List<Slot> other = otherSide(s, slot);
        boolean push = steps < 0;
        int direction = DeuConfig.get().mtDirection;
        if (direction == 1 || direction == 2 && isAbove(other, slot)) push = !push;
        int count = Math.abs(steps);

        if (Containers.isResult(slot)) {
            takeResult(s, slot, other, count, push);
            return;
        }
        ItemStack carried = Containers.carried(s);
        if (!carried.isEmpty() && Containers.compatible(carried, stack)) return;
        if (push) push(s, slot, other, count);
        else pull(s, slot, other, count);
    }

    /** das Inventar gegenueber: von den eigenen Faechern aus das andere und umgekehrt */
    private static List<Slot> otherSide(AbstractContainerScreen<?> s, Slot slot) {
        boolean fromPlayer = Containers.isPlayerSlot(slot);
        List<Slot> list = new ArrayList<>();
        for (Slot other : s.getMenu().slots) {
            if (Containers.isPlayerSlot(other) != fromPlayer && !Containers.isIgnored(s, other)) list.add(other);
        }
        return list;
    }

    private static boolean isAbove(List<Slot> other, Slot slot) {
        int above = 0;
        for (Slot o : other) if (o.y < slot.y) above++;
        return above > other.size() - above;
    }

    /** Faecher gegenueber, die Gegenstaende annehmen: erst angefangene Stapel, dann leere */
    private static List<Slot> targets(List<Slot> other, ItemStack stack, int count) {
        List<Slot> found = new ArrayList<>();
        int space = 0;
        for (int pass = 0; pass < 2 && space < count; pass++) {
            for (Slot slot : other) {
                if (space >= count) break;
                if (Containers.isResult(slot)) continue;
                ItemStack there = slot.getItem();
                if (pass == 0 ? there.isEmpty() || !Containers.compatible(stack, there) : !there.isEmpty() || !slot.mayPlace(stack)) continue;
                int free = Containers.limit(slot, stack) - there.getCount();
                if (free <= 0) continue;
                found.add(slot);
                space += free;
            }
        }
        return found;
    }

    private static int space(List<Slot> slots, ItemStack stack) {
        int space = 0;
        for (Slot slot : slots) space += Math.max(0, Containers.limit(slot, stack) - slot.getItem().getCount());
        return space;
    }

    /** Mausrad nach unten: vom Fach unter der Maus nach gegenueber */
    private static void push(AbstractContainerScreen<?> s, Slot slot, List<Slot> other, int count) {
        ItemStack carried = Containers.carried(s).copy();
        if (!carried.isEmpty() && !slot.mayPlace(carried)) return;
        ItemStack stack = slot.getItem().copy();
        count = Math.min(count, stack.getCount());
        while (count > 0 && slot.hasItem()) {
            List<Slot> targets = targets(other, stack, count);
            if (targets.isEmpty()) return;
            boolean whole = carried.isEmpty() && slot.getItem().getCount() <= count;
            Containers.click(s, slot, whole || !carried.isEmpty() ? Containers.LEFT : Containers.RIGHT);
            int picked = Containers.carried(s).getCount();
            int moving = Math.min(count, picked);
            int moved = 0;
            for (Slot target : targets) {
                while (moved < moving && !Containers.carried(s).isEmpty()
                        && target.getItem().getCount() < Containers.limit(target, stack)) {
                    int before = Containers.carried(s).getCount();
                    Containers.click(s, target, Containers.RIGHT);
                    if (Containers.carried(s).getCount() >= before) break;
                    moved++;
                }
            }
            // Rest zuruecklegen bzw. den vorher gehaltenen Gegenstand wieder aufnehmen
            if (!Containers.carried(s).isEmpty() || !carried.isEmpty()) Containers.click(s, slot, Containers.LEFT);
            if (moved == 0) return;
            count -= moved;
        }
    }

    /** Mausrad nach oben: von gegenueber in das Fach unter der Maus */
    private static void pull(AbstractContainerScreen<?> s, Slot slot, List<Slot> other, int count) {
        ItemStack stack = slot.getItem().copy();
        count = Math.min(count, Containers.limit(slot, stack) - stack.getCount());
        while (count > 0) {
            Slot source = source(other, stack);
            if (source == null) return;
            ItemStack carried = Containers.carried(s).copy();
            if (!carried.isEmpty() && (!slot.mayPlace(carried) || !source.mayPlace(carried))) return;
            int there = source.getItem().getCount();

            if (Containers.isResult(source)) {
                // Ergebnisfach: nur der ganze Posten, und nur wenn er noch passt
                if (!carried.isEmpty() || slot.getItem().getCount() + there > Containers.limit(slot, stack)) return;
                Containers.click(s, slot, Containers.LEFT);
                Containers.click(s, source, Containers.LEFT);
                Containers.click(s, slot, Containers.LEFT);
                count -= there;
                continue;
            }

            Containers.click(s, source, carried.isEmpty() && there == 1 || !carried.isEmpty() ? Containers.LEFT : Containers.RIGHT);
            int picked = Containers.carried(s).getCount();
            if (picked == 0) return;
            int moving = Math.min(count, picked);
            int before = slot.getItem().getCount();
            if (moving == picked) {
                Containers.click(s, slot, Containers.LEFT);
            } else {
                for (int i = 0; i < moving; i++) Containers.click(s, slot, Containers.RIGHT);
            }
            int moved = slot.getItem().getCount() - before;
            if (!Containers.carried(s).isEmpty() || !carried.isEmpty()) Containers.click(s, source, Containers.LEFT);
            if (moved <= 0) return;
            count -= moved;
        }
    }

    private static Slot source(List<Slot> other, ItemStack stack) {
        boolean fromEnd = DeuConfig.get().mtOrder == 1;
        for (int i = 0; i < other.size(); i++) {
            Slot slot = other.get(fromEnd ? other.size() - 1 - i : i);
            if (slot.hasItem() && Containers.compatible(stack, slot.getItem())) return slot;
        }
        return null;
    }

    /** Mausrad ueber dem Ergebnisfach: pro Raste ein ganzer Posten */
    private static void takeResult(AbstractContainerScreen<?> s, Slot result, List<Slot> other, int count, boolean push) {
        ItemStack stack = result.getItem().copy();
        ItemStack carried = Containers.carried(s);
        if (!Containers.compatible(stack, carried)) return;
        if (!carried.isEmpty()) {
            for (int i = 0; i < count; i++) Containers.click(s, result, Containers.LEFT);
            return;
        }
        if (!push) return;
        for (int i = 0; i < count; i++) {
            if (!result.hasItem() || !Containers.compatible(stack, result.getItem())) return;
            int batch = result.getItem().getCount();
            List<Slot> targets = targets(other, stack, batch);
            if (space(targets, stack) < batch) return;
            Containers.click(s, result, Containers.LEFT);
            for (int t = 0; t < targets.size(); t++) {
                Slot target = targets.get(t);
                int free = Containers.limit(target, stack) - target.getItem().getCount();
                if (t == targets.size() - 1) {
                    Containers.click(s, target, Containers.LEFT);
                } else {
                    for (int n = 0; n < free && !Containers.carried(s).isEmpty(); n++) Containers.click(s, target, Containers.RIGHT);
                }
            }
        }
    }
}
