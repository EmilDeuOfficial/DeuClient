package eu.deusmp.deucore;

import eu.deusmp.deucore.mixin.ContainerBoundsAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BeaconMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Inventory Tweaks: ist der Stapel in der Hand aufgebraucht (Block gesetzt, Essen gegessen, Werkzeug
 * zerbrochen), kommt der naechste passende aus dem Inventar nach; Knoepfe und die mittlere Maustaste sortieren.
 * Beides geht ueber ganz normale Inventar-Klicks.
 */
public final class InventoryTweaks {
    private InventoryTweaks() {}

    /** Ist Inventory Profiles Next installiert, uebernimmt es Nachfuellen und Sortieren */
    public static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("inventoryprofilesnext");

    private static final int OFFHAND = 40;
    private static final int FIRST_MAIN = 9;
    private static final int LAST_MAIN = 35;
    /** So lange nach Benutzen/Angreifen darf ein leerer Stapel als verbraucht gelten (deckt auch den Ping ab) */
    private static final int ACTION_TICKS = 20;
    /** Kurz warten, damit die Antwort des Servers (z. B. die leere Schuessel) da ist */
    private static final int DELAY_TICKS = 2;

    private static final class Hand {
        int slot = -1;
        ItemStack before = ItemStack.EMPTY;
        int total;
        ItemStack wanted;
        int due;

        void forget() {
            slot = -1;
            before = ItemStack.EMPTY;
            wanted = null;
        }
    }

    private static final Hand MAIN = new Hand();
    private static final Hand OFF = new Hand();
    private static int clock;
    private static int lastAction = -1000;
    private static int lastDrop = -1000;

    /** Benutzen oder Angreifen (auch ein ganz kurzer Klick) */
    public static void noteAction() {
        lastAction = clock + 1;
    }

    /** Weggeworfen: dann wird nicht nachgefuellt */
    public static void noteDrop() {
        lastDrop = clock + 1;
    }

    public static void tick(Minecraft mc) {
        clock++;
        LocalPlayer player = mc.player;
        DeuConfig cfg = DeuConfig.get();
        if (REPLACED || !cfg.invTweaks || !cfg.invRefill || player == null || mc.gameMode == null || mc.gui.screen() != null
                || !player.isAlive() || player.isSpectator() || player.hasInfiniteMaterials() || player.containerMenu != player.inventoryMenu) {
            MAIN.forget();
            OFF.forget();
            return;
        }
        if (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown()) lastAction = clock;
        follow(mc, player, MAIN, player.getInventory().getSelectedSlot());
        follow(mc, player, OFF, OFFHAND);
    }

    private static void follow(Minecraft mc, LocalPlayer player, Hand hand, int slot) {
        Inventory inventory = player.getInventory();
        ItemStack now = inventory.getItem(slot);
        if (hand.slot != slot) {
            hand.wanted = null;
        } else if (hand.wanted != null) {
            if (clock >= hand.due) {
                if (usedUp(hand.wanted, now)) refill(mc, player, slot, hand.wanted);
                hand.wanted = null;
                now = inventory.getItem(slot);
            }
        } else if (usedUp(hand.before, now) && clock - lastAction <= ACTION_TICKS && clock - lastDrop > 5
                // nur verbraucht, nicht bloss woandershin gelegt (Taste F, Ruestung anziehen)
                && count(inventory, hand.before.getItem()) < hand.total && wants(hand.before)) {
            hand.wanted = hand.before;
            hand.due = clock + DELAY_TICKS;
        }
        hand.slot = slot;
        hand.before = now.copy();
        hand.total = now.isEmpty() ? 0 : count(inventory, now.getItem());
    }

    private static boolean consumable(ItemStack stack) {
        return stack.has(DataComponents.FOOD) || stack.is(Items.POTION) || stack.is(Items.MILK_BUCKET);
    }

    private static boolean usedUp(ItemStack was, ItemStack now) {
        // Totems werden absichtlich nie nachgelegt (Auto-Totem ist auf Servern verboten)
        if (was.isEmpty() || was.is(Items.TOTEM_OF_UNDYING)) return false;
        if (now.isEmpty()) return true;
        // beim Essen und Trinken bleibt die Schuessel, Flasche oder der Eimer in der Hand
        return consumable(was) && now.getItem() != was.getItem()
                && (now.is(Items.BOWL) || now.is(Items.GLASS_BOTTLE) || now.is(Items.BUCKET));
    }

    private static boolean wants(ItemStack stack) {
        DeuConfig cfg = DeuConfig.get();
        if (consumable(stack)) return cfg.invFood;
        if (stack.isDamageableItem()) return cfg.invTools;
        return cfg.invStacks;
    }

    private static int count(Inventory inventory, Item item) {
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() == item) total += stack.getCount();
        }
        return total;
    }

    private static void refill(Minecraft mc, LocalPlayer player, int hand, ItemStack wanted) {
        int source = find(player.getInventory(), wanted);
        if (source < 0) return;
        // Tauschen mit einem Klick: im eigenen Inventar sind die Fachnummern 9 bis 35 gleich den Inventarplaetzen
        mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, source, hand, ContainerInput.SWAP, player);
    }

    /** Passender Stapel im Hauptinventar: bei Werkzeug das haltbarste, sonst der kleinste gleiche */
    private static int find(Inventory inventory, ItemStack wanted) {
        boolean tool = wanted.isDamageableItem();
        int best = -1;
        for (int i = FIRST_MAIN; i <= LAST_MAIN; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty()) continue;
            if (tool ? stack.getItem() != wanted.getItem() : !ItemStack.isSameItemSameComponents(stack, wanted)) continue;
            if (best < 0) best = i;
            else if (tool ? stack.getDamageValue() < inventory.getItem(best).getDamageValue()
                    : stack.getCount() < inventory.getItem(best).getCount()) best = i;
        }
        if (best >= 0 || !DeuConfig.get().invAnyFood || !wanted.has(DataComponents.FOOD)) return best;
        for (int i = FIRST_MAIN; i <= LAST_MAIN; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.has(DataComponents.FOOD) && !special(stack)) return i;
        }
        return -1;
    }

    /** Essen, das man nicht versehentlich essen moechte */
    private static boolean special(ItemStack stack) {
        return stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE) || stack.is(Items.CHORUS_FRUIT)
                || stack.is(Items.ROTTEN_FLESH) || stack.is(Items.SPIDER_EYE) || stack.is(Items.POISONOUS_POTATO)
                || stack.is(Items.PUFFERFISH) || stack.is(Items.CHICKEN) || stack.is(Items.SUSPICIOUS_STEW);
    }

    /* ---------------- Sortieren ---------------- */

    public static final String[] SORT_BY = {"Kategorie", "Name", "Menge", "ID"};
    public static final String[] LAYOUTS = {"Fortlaufend", "In Reihen", "In Spalten"};
    public static final int PLAIN = 0;
    public static final int ROWS = 1;
    public static final int COLUMNS = 2;

    private static boolean maySort(LocalPlayer player) {
        DeuConfig cfg = DeuConfig.get();
        // im Kreativmodus kopiert die mittlere Taste Gegenstaende
        return !REPLACED && cfg.invTweaks && player != null && !player.hasInfiniteMaterials() && !player.isSpectator();
    }

    /** Das eigene Hauptinventar geht ueberall, sonst nur reine Lagerbehaelter */
    private static boolean sortable(AbstractContainerMenu menu, boolean own) {
        if (own) return true;
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof DispenserMenu || menu instanceof HopperMenu;
    }

    /** im eigenen Inventar bleiben Schnellleiste, Ruestung und Werkbank liegen */
    private static boolean inRegion(Slot slot, boolean own) {
        if (Containers.isPlayerSlot(slot) != own) return false;
        return !own || slot.getContainerSlot() >= FIRST_MAIN && slot.getContainerSlot() <= LAST_MAIN;
    }

    /** mittlere Maustaste auf ein Fach; true: sortiert */
    public static boolean middleClick(AbstractContainerScreen<?> screen, double x, double y) {
        if (!maySort(Minecraft.getInstance().player) || !DeuConfig.get().invSort) return false;
        Slot clicked = Containers.slotAt(screen, x, y);
        return clicked != null && sort(screen, Containers.isPlayerSlot(clicked), DeuConfig.get().invSortLayout);
    }

    /** Soll es Sortier-Knoepfe fuer das Inventar (own) bzw. den Behaelter geben? */
    public static boolean hasButtons(AbstractContainerScreen<?> screen, boolean own) {
        if (!maySort(Minecraft.getInstance().player) || !DeuConfig.get().invButtons) return false;
        if (screen instanceof CreativeModeInventoryScreen || !sortable(screen.getMenu(), own)) return false;
        // beim Leuchtfeuer liegen dort schon dessen eigene Knoepfe
        if (own && screen.getMenu() instanceof BeaconMenu) return false;
        return screen.getMenu().slots.stream().filter(s -> inRegion(s, own)).count() > 1;
    }

    /** Rechte obere Ecke ueber den Faechern: {rechter Rand, Oberkante der ersten Reihe} in Bildschirm-Koordinaten */
    public static int[] corner(AbstractContainerScreen<?> screen, boolean own) {
        ContainerBoundsAccessor bounds = (ContainerBoundsAccessor) screen;
        int right = 0;
        int top = Integer.MAX_VALUE;
        for (Slot slot : screen.getMenu().slots) {
            if (!inRegion(slot, own)) continue;
            right = Math.max(right, slot.x + 17);
            top = Math.min(top, slot.y - 1);
        }
        // bei Behaeltern steht der Knopf am Fensterrand, auch wenn die Faecher schmaler sind (Trichter, Werfer)
        if (!own) right = bounds.deucore$width() - 7;
        return new int[]{bounds.deucore$left() + right, bounds.deucore$top() + top};
    }

    public static boolean sort(AbstractContainerScreen<?> screen, boolean own, int layout) {
        LocalPlayer player = Minecraft.getInstance().player;
        AbstractContainerMenu menu = screen.getMenu();
        if (!maySort(player) || !sortable(menu, own) || !Containers.carried(screen).isEmpty()) return false;
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (!inRegion(slot, own)) continue;
            // Beutel wuerden beim Anklicken andere Gegenstaende schlucken
            if (slot.hasItem() && (Containers.isBundle(slot.getItem()) || !slot.mayPickup(player))) continue;
            slots.add(slot);
        }
        if (slots.size() < 2) return false;
        merge(screen, slots);
        if (!Containers.carried(screen).isEmpty()) return true;
        List<ItemStack> stacks = new ArrayList<>();
        for (Slot slot : slots) if (slot.hasItem()) stacks.add(slot.getItem().copy());
        stacks.sort(comparator(player, stacks));
        move(screen, slots, arrange(slots, stacks, layout));
        return true;
    }

    /** angefangene Stapel zusammenlegen */
    private static void merge(AbstractContainerScreen<?> screen, List<Slot> slots) {
        for (int i = 0; i < slots.size(); i++) {
            Slot into = slots.get(i);
            for (int j = slots.size() - 1; j > i; j--) {
                ItemStack target = into.getItem();
                if (target.isEmpty() || target.getCount() >= Containers.limit(into, target)) break;
                Slot from = slots.get(j);
                ItemStack stack = from.getItem();
                if (stack.isEmpty() || !ItemStack.isSameItemSameComponents(target, stack) || stack.getCount() >= Containers.limit(from, stack)) continue;
                Containers.click(screen, from, Containers.LEFT);
                Containers.click(screen, into, Containers.LEFT);
                if (!Containers.carried(screen).isEmpty()) Containers.click(screen, from, Containers.LEFT);
                if (!Containers.carried(screen).isEmpty()) return;
            }
        }
    }

    /** Reihenfolge laut Einstellung; gleiche Gegenstaende bleiben immer beieinander, volle Stapel zuerst */
    private static Comparator<ItemStack> comparator(LocalPlayer player, List<ItemStack> stacks) {
        DeuConfig cfg = DeuConfig.get();
        Comparator<ItemStack> first = switch (Math.floorMod(cfg.invSortBy, SORT_BY.length)) {
            case 0 -> {
                Map<Item, Integer> order = creativeOrder(player);
                yield Comparator.comparingInt(s -> order.getOrDefault(s.getItem(), Integer.MAX_VALUE));
            }
            case 1 -> {
                Collator names = Collator.getInstance(Locale.ROOT);
                yield (a, b) -> names.compare(a.getHoverName().getString(), b.getHoverName().getString());
            }
            case 2 -> {
                Map<Item, Integer> total = new HashMap<>();
                for (ItemStack s : stacks) total.merge(s.getItem(), s.getCount(), Integer::sum);
                yield Comparator.comparingInt(s -> -total.get(s.getItem()));
            }
            default -> Comparator.comparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem()));
        };
        if (cfg.invSortReverse) first = first.reversed();
        return first.thenComparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem()))
                .thenComparingInt(ItemStack::getDamageValue)
                .thenComparing(s -> s.getHoverName().getString())
                .thenComparingInt(s -> s.getComponentsPatch().hashCode())
                .thenComparing(Comparator.comparingInt(ItemStack::getCount).reversed());
    }

    /** Die Reihenfolge aus dem Kreativ-Inventar: Baubloecke, Natur, Redstone, Werkzeug, Essen ... */
    private static Map<Item, Integer> creativeOrder(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        // bewusst anders als das Kreativ-Inventar selbst: so baut es sich beim naechsten Oeffnen samt Suche neu auf
        boolean operator = player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get();
        CreativeModeTabs.tryRebuildTabContents(player.connection.enabledFeatures(), !operator, player.connection.registryAccess());
        Map<Item, Integer> order = new HashMap<>();
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            for (ItemStack stack : tab.getDisplayItems()) order.putIfAbsent(stack.getItem(), order.size());
        }
        return order;
    }

    /** Welcher Stapel in welches Fach soll; in Reihen oder Spalten beginnt jede Sorte neu, solange der Platz reicht */
    private static Map<Slot, ItemStack> arrange(List<Slot> slots, List<ItemStack> stacks, int layout) {
        List<Slot> order = new ArrayList<>(slots);
        ToIntFunction<Slot> line = layout == COLUMNS ? s -> s.x : s -> s.y;
        if (layout != PLAIN) order.sort(Comparator.comparingInt(line).thenComparingInt(layout == COLUMNS ? s -> s.y : s -> s.x));
        Map<Slot, ItemStack> wanted = new HashMap<>();
        int at = 0;
        for (int i = 0, end; i < stacks.size(); i = end) {
            end = i + 1;
            while (end < stacks.size() && stacks.get(end).getItem() == stacks.get(i).getItem()) end++;
            if (layout != PLAIN && at > 0 && at < order.size() && line.applyAsInt(order.get(at)) == line.applyAsInt(order.get(at - 1))) {
                int next = at;
                while (next < order.size() && line.applyAsInt(order.get(next)) == line.applyAsInt(order.get(at - 1))) next++;
                if (order.size() - next >= stacks.size() - i) at = next;
            }
            for (int k = i; k < end; k++) wanted.put(order.get(at++), stacks.get(k));
        }
        return wanted;
    }

    private static boolean equal(ItemStack a, ItemStack b) {
        return a.getCount() == b.getCount() && ItemStack.isSameItemSameComponents(a, b);
    }

    private static boolean fits(Slot slot, Map<Slot, ItemStack> wanted) {
        ItemStack want = wanted.get(slot);
        return want != null && equal(slot.getItem(), want);
    }

    /** bringt jeden Stapel mit Tauschen an seinen Platz */
    private static void move(AbstractContainerScreen<?> screen, List<Slot> slots, Map<Slot, ItemStack> wanted) {
        // volle Stapel zuerst: so trifft nie ein halber auf einen vollen desselben Gegenstands
        List<Slot> targets = new ArrayList<>(slots);
        targets.removeIf(s -> !wanted.containsKey(s));
        targets.sort(Comparator.comparingInt((Slot s) -> wanted.get(s).getCount()).reversed());
        Set<Slot> done = new HashSet<>();
        for (Slot slot : slots) if (fits(slot, wanted)) done.add(slot);
        for (Slot here : targets) {
            if (done.contains(here)) continue;
            for (Slot there : slots) {
                if (there == here || done.contains(there) || !equal(there.getItem(), wanted.get(here))) continue;
                // aufnehmen, ablegen (tauscht) und das Verdraengte an den alten Platz legen
                Containers.click(screen, there, Containers.LEFT);
                Containers.click(screen, here, Containers.LEFT);
                if (!Containers.carried(screen).isEmpty()) Containers.click(screen, there, Containers.LEFT);
                done.add(here);
                if (fits(there, wanted)) done.add(there);
                break;
            }
            if (!Containers.carried(screen).isEmpty()) return;
        }
    }
}
