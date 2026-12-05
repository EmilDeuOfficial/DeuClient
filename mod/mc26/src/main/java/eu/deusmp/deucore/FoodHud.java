package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.compat.Platform;
import eu.deusmp.deucore.mixin.FoodDataAccessor;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Random;

/**
 * Food HUD, wie die Mod AppleSkin (gemeinfrei, Unlicense): gleiche Farben, gleiche Zeichenweise. Saettigung als
 * goldener Rand, Erschoepfung als Raster hinter der Leiste, beim Halten von Essen blinken Hunger, Saettigung und Leben,
 * die es bringen wuerde, und im Tooltip stehen die Werte als Symbole.
 */
public final class FoodHud {
    private FoodHud() {}

    public static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("appleskin");

    private static final float FLASH_MAX = 0.65f;
    private static final Identifier ICONS = id("textures/gui/foodhud.png");
    private static final int ICONS_W = 81, ICONS_H = 41;
    private static final Identifier FOOD_EMPTY = vanilla("hud/food_empty"), FOOD_HALF = vanilla("hud/food_half"), FOOD_FULL = vanilla("hud/food_full");
    private static final Identifier ROT_EMPTY = vanilla("hud/food_empty_hunger"), ROT_HALF = vanilla("hud/food_half_hunger"),
            ROT_FULL = vanilla("hud/food_full_hunger");
    private static final Identifier HEART_EMPTY = vanilla("hud/heart/container"), HEART_HALF = vanilla("hud/heart/half"),
            HEART_FULL = vanilla("hud/heart/full");
    private static final Identifier HARD_EMPTY = vanilla("hud/heart/container_hardcore"), HARD_HALF = vanilla("hud/heart/hardcore_half"),
            HARD_FULL = vanilla("hud/heart/hardcore_full");

    private static final Style GLYPHS = Style.EMPTY.withFont(new FontDescription.Resource(id("food")));
    private static final String FULL = "", HALF = "", ROTTEN = "", ROTTEN_HALF = "", EMPTY = "", ROTTEN_EMPTY = "";
    /** Saettigung im Tooltip: bis 1/4, 1/2, 3/4, voll und leer */
    private static final String QUARTER = "", TWO = "", THREE = "", WHOLE = "", NONE = "";
    /** zurueck: ein Punkt (Abstand der Schrift) bzw. ein ganzes Keulensymbol */
    private static final String CLOSER = "", BACK = "";

    /* Blinken wie im Original: auf und ab in Achteln je Tick, oben und unten kurz stehend */
    private static float wave;
    private static int direction = 1;
    private static float flash;

    /* Wackeln der Leisten wie in Minecraft, damit die Zeichen auf den Symbolen bleiben */
    private static final Random RANDOM = new Random();
    private static final int[] FOOD_Y = new int[10];
    private static int[] heartY = new int[0];
    private static int offsetsAt = -1;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, path);
    }

    private static Identifier vanilla(String path) {
        return Identifier.withDefaultNamespace(path);
    }

    static void register() {
        if (REPLACED) return;
        HudElementRegistry.attachElementBefore(VanillaHudElements.FOOD_BAR, id("exhaustion"), FoodHud::underlay);
        HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, id("saturation"), FoodHud::food);
        HudElementRegistry.attachElementAfter(VanillaHudElements.HEALTH_BAR, id("healing"), FoodHud::healing);
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            DeuConfig cfg = DeuConfig.get();
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (!cfg.foodHud || !cfg.foodHudTooltip || food == null) return;
            if (cfg.foodHudTooltipShift && !Platform.keyDown(InputConstants.KEY_LSHIFT) && !Platform.keyDown(InputConstants.KEY_RSHIFT)) return;
            if (food.nutrition() <= 0) return;
            lines.add(hungerRow(food.nutrition(), harmful(stack)));
            lines.add(saturationRow(food.saturation()));
        });
    }

    static void tick(Minecraft mc) {
        if (REPLACED || mc.player == null || held(mc.player) == null) {
            wave = 0;
            flash = 0;
            direction = 1;
            return;
        }
        wave += direction * 0.125f;
        if (wave >= 1.5f) direction = -1;
        else if (wave <= -0.5f) direction = 1;
        flash = Math.max(0f, Math.min(1f, wave)) * FLASH_MAX;
    }

    /* ---------------- Tooltip ---------------- */

    /** Keulen von rechts nach links wie auf der Leiste, ab elf mit Anzahl */
    private static Component hungerRow(int points, boolean rotten) {
        int bars = (points + 1) / 2;
        String more = null;
        if (bars > 10) {
            more = " x" + bars;
            bars = 1;
        }
        StringBuilder icons = new StringBuilder();
        for (int i = (bars - 1) * 2; i >= 0; i -= 2) {
            boolean half = points - 1 == i;
            icons.append(rotten ? ROTTEN_EMPTY : EMPTY).append(BACK)
                    .append(rotten ? (half ? ROTTEN_HALF : ROTTEN) : half ? HALF : FULL).append(CLOSER);
        }
        return row(icons.toString(), more);
    }

    private static Component saturationRow(float saturation) {
        int bars = (int) Math.ceil(saturation / 2f);
        String more = null;
        if (bars > 10 || bars == 0) {
            more = " x" + bars;
            bars = 1;
        }
        MutableComponent icons = Component.empty();
        for (int i = (bars - 1) * 2; i >= 0; i -= 2) {
            float part = (saturation - i) / 2f;
            String icon = part >= 1 ? WHOLE : part > 0.5f ? THREE : part > 0.25f ? TWO : part > 0 ? QUARTER : NONE;
            Style style = part > 0 ? GLYPHS : GLYPHS.withColor(0x808080);
            icons.append(Component.literal(icon + CLOSER).withStyle(style));
        }
        if (more != null) icons.append(Component.literal(more).withStyle(Style.EMPTY.withColor(0xAAAAAA)));
        return icons;
    }

    private static Component row(String icons, String more) {
        MutableComponent line = Component.empty().append(Component.literal(icons).withStyle(GLYPHS));
        if (more != null) line.append(Component.literal(more).withStyle(Style.EMPTY.withColor(0xAAAAAA)));
        return line;
    }

    /* ---------------- Leisten ---------------- */

    private static LocalPlayer shown() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!DeuConfig.get().foodHud || player == null || mc.level == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer()
                || player.getVehicle() instanceof LivingEntity) return null; // beim Reiten steht dort das Reittier
        return player;
    }

    /**
     * Der Server schickt die Saettigung nur zusammen mit Leben oder Hunger und die Erschoepfung gar nicht: im
     * Einzelspieler steht beides direkt beim Server-Spieler.
     */
    private static Player source(LocalPlayer player) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        Player own = server == null ? null : server.getPlayerList().getPlayer(player.getUUID());
        return own != null ? own : player;
    }

    private static float exhaustion(LocalPlayer player) {
        return ((FoodDataAccessor) source(player).getFoodData()).deucore$exhaustion();
    }

    private static int white(float alpha) {
        return (int) (Math.max(0f, Math.min(1f, alpha)) * 255) << 24 | 0xFFFFFF;
    }

    private static void underlay(GuiGraphicsExtractor g, DeltaTracker delta) {
        LocalPlayer player = shown();
        if (player == null || !DeuConfig.get().foodHudExhaustion) return;
        int width = (int) (Math.min(1f, Math.max(0f, exhaustion(player) / 4f)) * ICONS_W);
        if (width <= 0) return;
        int right = g.guiWidth() / 2 + 91, y = g.guiHeight() - 39;
        g.blit(RenderPipelines.GUI_TEXTURED, ICONS, right - width, y, ICONS_W - width, 18f, width, 9, ICONS_W, ICONS_H, white(0.75f));
    }

    private static void food(GuiGraphicsExtractor g, DeltaTracker delta) {
        LocalPlayer player = shown();
        if (player == null) return;
        DeuConfig cfg = DeuConfig.get();
        offsets(player);
        int right = g.guiWidth() / 2 + 91, y = g.guiHeight() - 39;
        float saturation = source(player).getFoodData().getSaturationLevel();
        if (cfg.foodHudSaturation) saturation(g, right, y, saturation, 0, 1f);
        ItemStack stack = held(player);
        if (stack == null || !cfg.foodHudPreview || flash <= 0) return;
        FoodProperties food = stack.get(DataComponents.FOOD);
        int hunger = player.getFoodData().getFoodLevel();
        hunger(g, right, y, hunger, food.nutrition(), harmful(stack));
        int newHunger = hunger + food.nutrition();
        float gained = saturation + food.saturation() > newHunger ? newHunger - saturation : food.saturation();
        if (cfg.foodHudSaturation && gained != 0) saturation(g, right, y, saturation, gained, flash);
    }

    private static void saturation(GuiGraphicsExtractor g, int right, int y, float level, float gained, float alpha) {
        float total = Math.max(0f, Math.min(20f, level + gained));
        int start = gained != 0 ? (int) Math.max(level / 2f, 0) : 0;
        for (int i = start; i < (int) Math.ceil(total / 2f); i++) {
            float part = total / 2f - i;
            int u = part >= 1 ? 27 : part > 0.5f ? 18 : part > 0.25f ? 9 : 0;
            g.blit(RenderPipelines.GUI_TEXTURED, ICONS, right - i * 8 - 9, y + FOOD_Y[i], (float) u, 0f, 9, 9, ICONS_W, ICONS_H, white(alpha));
        }
    }

    /** die Keulen, die dazukaemen: blass der Hintergrund, darauf das blinkende Symbol */
    private static void hunger(GuiGraphicsExtractor g, int right, int y, int level, int restored, boolean rotten) {
        if (restored <= 0) return;
        int total = Math.max(0, Math.min(20, level + restored));
        for (int i = Math.max(0, level / 2); i < (total + 1) / 2; i++) {
            int x = right - i * 8 - 9, top = y + FOOD_Y[i];
            g.blitSprite(RenderPipelines.GUI_TEXTURED, rotten ? ROT_EMPTY : FOOD_EMPTY, x, top, 9, 9, white(flash * 0.25f));
            boolean half = i * 2 + 1 == total;
            Identifier icon = rotten ? (half ? ROT_HALF : ROT_FULL) : half ? FOOD_HALF : FOOD_FULL;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, icon, x, top, 9, 9, white(flash));
        }
    }

    private static void healing(GuiGraphicsExtractor g, DeltaTracker delta) {
        LocalPlayer player = shown();
        if (player == null || !DeuConfig.get().foodHudHealth || flash <= 0) return;
        ItemStack stack = held(player);
        // ab 18 Hunger heilt man ohnehin gerade, dann waere die Vorschau verwirrend
        if (stack == null || player.getFoodData().getFoodLevel() >= 18 || player.level().getDifficulty() == Difficulty.PEACEFUL
                || player.hasEffect(MobEffects.POISON) || player.hasEffect(MobEffects.WITHER) || player.hasEffect(MobEffects.REGENERATION)) return;
        float health = player.getHealth();
        float after = Math.min(health + estimate(player, stack), player.getMaxHealth());
        if (after <= health) return;
        offsets(player);
        boolean hardcore = player.level().getLevelData().isHardcore();
        int left = g.guiWidth() / 2 - 91, y = g.guiHeight() - 39;
        int total = (int) Math.ceil(after);
        for (int i = (int) (Math.ceil(health) / 2f); i < Math.min(heartY.length, (int) Math.ceil(after / 2f)); i++) {
            int x = left + i % 10 * 8, top = y + heartY[i];
            g.blitSprite(RenderPipelines.GUI_TEXTURED, hardcore ? HARD_EMPTY : HEART_EMPTY, x, top, 9, 9, white(flash * 0.25f));
            boolean half = i * 2 + 1 == total;
            Identifier icon = hardcore ? (half ? HARD_HALF : HARD_FULL) : half ? HEART_HALF : HEART_FULL;
            g.blitSprite(RenderPipelines.GUI_TEXTURED, icon, x, top, 9, 9, white(flash));
        }
    }

    /** so viel Leben bringt das Essen ungefaehr, ueber die natuerliche Heilung und eine Regeneration des Essens */
    private static float estimate(LocalPlayer player, ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        float healed = stack.is(Items.GOLDEN_APPLE) ? 4 : stack.is(Items.ENCHANTED_GOLDEN_APPLE) ? 16 : 0;
        int hunger = Math.min(player.getFoodData().getFoodLevel() + food.nutrition(), 20);
        if (hunger < 18) return healed;
        float saturation = Math.min(source(player).getFoodData().getSaturationLevel() + food.saturation(), hunger);
        float exhaustion = exhaustion(player);
        float missing = player.getMaxHealth() - player.getHealth();
        for (int step = 0; step < 400 && hunger >= 18 && healed < missing; step++) {
            while (exhaustion > 4) {
                exhaustion -= 4;
                if (saturation > 0) saturation = Math.max(saturation - 1, 0);
                else hunger--;
            }
            if (hunger >= 20 && saturation > 0.001f) { // satt: schnelle Heilung aus der Saettigung
                float used = Math.min(saturation, 6);
                healed += used / 6;
                exhaustion += used;
            } else if (hunger >= 18) {
                healed += 1;
                exhaustion += 6;
            }
        }
        return healed;
    }

    /** dieselben Zufallszahlen wie Minecraft: erst die Herzen, dann die Keulen */
    private static void offsets(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        int ticks = mc.gui.hud.getGuiTicks();
        if (ticks == offsetsAt) return;
        offsetsAt = ticks;
        int hearts = (int) Math.ceil((player.getMaxHealth() + Math.ceil(player.getAbsorptionAmount())) / 2f);
        if (hearts < 0 || hearts > 1000) hearts = 0;
        int rowHeight = Math.max(10 - ((int) Math.ceil(hearts / 10f) - 2), 3);
        int hunger = player.getFoodData().getFoodLevel();
        boolean shakeFood = player.getFoodData().getSaturationLevel() <= 0f && ticks % (hunger * 3 + 1) == 0;
        boolean shakeHearts = Math.ceil(player.getHealth()) <= 4;
        RANDOM.setSeed(ticks * 312871);
        if (heartY.length != hearts) heartY = new int[hearts];
        for (int i = hearts - 1; i >= 0; i--) heartY[i] = -(i / 10 * rowHeight) + (shakeHearts ? RANDOM.nextInt(2) : 0);
        for (int i = 0; i < 10; i++) FOOD_Y[i] = shakeFood ? RANDOM.nextInt(3) - 1 : 0;
    }

    /** das Essen in der Haupthand, sonst in der Nebenhand, wenn man es gerade essen koennte */
    private static ItemStack held(LocalPlayer player) {
        boolean full = player.getFoodData().getFoodLevel() >= 20;
        for (ItemStack stack : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem()}) {
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food != null && (!full || food.canAlwaysEat())) return stack;
        }
        return null;
    }

    /** Essen, das krank machen kann: mit gruenen Keulen */
    private static boolean harmful(ItemStack stack) {
        return stack.is(Items.ROTTEN_FLESH) || stack.is(Items.CHICKEN) || stack.is(Items.SPIDER_EYE)
                || stack.is(Items.POISONOUS_POTATO) || stack.is(Items.PUFFERFISH);
    }
}
