package eu.deusmp.deucore;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * Simple Voice Chat schaltet das Mikrofon von Haus aus mit M stumm - das ist beim DeuClient die Weltkarte. Die Vorgabe
 * wird einmal auf K gelegt; wer danach selbst wieder M einstellt, behaelt M.
 */
public final class VoiceChatKeys {
    private VoiceChatKeys() {}

    private static boolean done;

    /** jeden Client-Tick, bis einmal erledigt */
    public static void tick(Minecraft mc) {
        if (done) return;
        done = true;
        DeuConfig cfg = DeuConfig.get();
        if (cfg.voiceMuteMoved || !FabricLoader.getInstance().isModLoaded("voicechat")) return;
        for (KeyMapping mapping : mc.options.keyMappings) {
            if (!mapping.getName().equals("key.mute_microphone")) continue;
            if (mapping.saveString().equals("key.keyboard.m")) {
                mapping.setKey(InputConstants.getKey("key.keyboard.k"));
                KeyMapping.resetMapping();
                mc.options.save();
            }
            cfg.voiceMuteMoved = true;
            DeuConfig.save();
            return;
        }
    }
}
