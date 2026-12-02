package eu.deusmp.deucore;

import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

/**
 * NoFog: entfernt den Sichtweiten- und Wetternebel, auf Wunsch auch den unter Wasser und in Lava (viele Server
 * verbieten die Sicht in Lava, darum ist das aus). Blindheit, Dunkelheit und Pulverschnee behalten ihren Nebel.
 */
public final class NoFog {
    private NoFog() {}

    /** So weit weg beginnt der Nebel, dass er nie zu sehen ist */
    public static final float FAR = 1_000_000f;

    /** true: der Nebel dieses Bildes wird entfernt */
    public static boolean removes(FogType fluid) {
        DeuConfig cfg = DeuConfig.get();
        if (!cfg.noFog) return false;
        if (Minecraft.getInstance().getCameraEntity() instanceof LivingEntity viewer
                && (viewer.hasEffect(MobEffects.BLINDNESS) || viewer.hasEffect(MobEffects.DARKNESS))) {
            return false;
        }
        return fluid != FogType.POWDER_SNOW && (fluid != FogType.WATER || cfg.noFogWater) && (fluid != FogType.LAVA || cfg.noFogLava);
    }
}
