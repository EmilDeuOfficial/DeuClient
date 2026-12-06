package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.compat.Platform;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Haltbarkeit im Tooltip wie bei der Mod Durability Tooltip: "Durability: 209 / 250" in Grau, die verbleibende Zahl je
 * nach Zustand gruen, gold oder rot. Alternativ als Balken "[███▒▒▒▒▒▒▒]" oder als Wort ("Slightly damaged"). Die
 * Zeile steht ganz unten; mit F3 + H schreibt das Spiel sie selbst dazu.
 */
public final class Durability {
    private Durability() {}

    public static final String[] STYLES = {"Zahlen", "Balken", "Text"};
    public static final String[] COLORS = {"Nach Zustand", "Gold", "Grau"};
    private static final int GRAY = 0xAAAAAA, GREEN = 0x55FF55, GOLD = 0xFFAA00, RED = 0xFF5555;
    private static final int BAR = 10;

    static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            DeuConfig cfg = DeuConfig.get();
            if (!cfg.durability || !stack.isDamageableItem() || type.isAdvanced()) return;
            if (cfg.durabilityShift && !Platform.keyDown(InputConstants.KEY_LSHIFT) && !Platform.keyDown(InputConstants.KEY_RSHIFT)) return;
            int max = stack.getMaxDamage(), left = max - stack.getDamageValue();
            if (max <= 0 || left >= max && !cfg.durabilityFull) return;
            append(lines, left, max, cfg);
        });
    }

    private static Component part(String text, int color) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color));
    }

    /** Farbe des wechselnden Teils: gruen ab 40 %, gold ab 10 %, darunter rot (oder immer gold bzw. grau) */
    private static int reactive(int left, int max, int style) {
        return switch (style) {
            case 1 -> GOLD;
            case 2 -> GRAY;
            default -> left >= 0.4f * max ? GREEN : left >= 0.1f * max ? GOLD : RED;
        };
    }

    private static void append(java.util.List<Component> lines, int left, int max, DeuConfig cfg) {
        int colors = Math.floorMod(cfg.durabilityColors, COLORS.length);
        int color = reactive(left, max, colors);
        MutableComponent label = Component.literal(Tr.t("Haltbarkeit") + ": ").withStyle(Style.EMPTY.withColor(GRAY));
        switch (Math.floorMod(cfg.durabilityStyle, STYLES.length)) {
            case 1 -> {
                // der Balken steht in einer eigenen Zeile unter der Beschriftung
                if (cfg.durabilityHint) lines.add(Component.literal(Tr.t("Haltbarkeit") + ":").withStyle(Style.EMPTY.withColor(GRAY)));
                int full = Math.round(BAR * left / (float) max);
                MutableComponent bar = Component.literal("[").withStyle(Style.EMPTY.withColor(GRAY));
                for (int i = 0; i < BAR; i++) bar.append(part(i < full ? "█" : "▒", color));
                lines.add(bar.append(Component.literal("]")));
            }
            case 2 -> {
                String word = left >= max ? "Neuwertig" : left >= 0.4f * max ? "Leicht beschädigt" : left >= 0.1f * max ? "Stark beschädigt"
                        : left > 0 ? "Fast kaputt" : "Kaputt";
                lines.add((cfg.durabilityHint ? label : Component.literal("").withStyle(Style.EMPTY.withColor(GRAY))).append(part(Tr.t(word), color)));
            }
            default -> {
                MutableComponent numbers = Component.literal("").withStyle(Style.EMPTY.withColor(GRAY));
                int maxColor = colors == 0 ? GRAY : color;
                if (left >= max) {
                    numbers.append(part(String.valueOf(max), maxColor));
                } else {
                    numbers.append(part(String.valueOf(left), color)).append(Component.literal(" / ")).append(part(String.valueOf(max), maxColor));
                }
                lines.add(cfg.durabilityHint ? label.append(numbers) : numbers);
            }
        }
    }
}
