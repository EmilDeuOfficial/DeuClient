package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import eu.deusmp.deucore.compat.Platform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

import java.util.HashSet;
import java.util.Set;

/**
 * Tastenkuerzel des DeuClients gelten nur genau so, wie sie belegt sind: ist eine weitere Taste gedrueckt, loesen sie
 * nicht aus. Laufen und Springen zaehlen nicht dazu, sonst ginge unterwegs nichts.
 */
public final class Keys {
    private Keys() {}

    /**
     * @param holding Taste zum Gedrueckthalten (Zoom): dabei darf man auch schleichen und sprinten
     * @param own     die Tasten des Kuerzels selbst
     */
    public static boolean only(boolean holding, int... own) {
        return others(holding, own) == 0;
    }

    /** Zahl der gedrueckten Tasten, die weder zum Kuerzel noch zum Bewegen gehoeren */
    public static int others(boolean holding, int... own) {
        Set<Integer> allowed = new HashSet<>();
        for (int key : own) allowed.add(key);
        Options options = Minecraft.getInstance().options;
        add(allowed, options.keyUp, options.keyLeft, options.keyDown, options.keyRight, options.keyJump);
        if (holding) add(allowed, options.keyShift, options.keySprint);
        return Platform.otherKeys(allowed::contains);
    }

    /** Tastennummer einer Belegung, -1 bei Maustasten und unbelegt */
    public static int code(KeyMapping mapping) {
        String name = mapping.saveString();
        return name.startsWith("key.keyboard.") ? InputConstants.getKey(name).getValue() : -1;
    }

    private static void add(Set<Integer> allowed, KeyMapping... mappings) {
        for (KeyMapping mapping : mappings) allowed.add(code(mapping));
    }
}
