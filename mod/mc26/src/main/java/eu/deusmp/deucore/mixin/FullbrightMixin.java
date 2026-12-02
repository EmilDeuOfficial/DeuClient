package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.DeuConfig;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fullbright: nur die Lichtberechnung tut so, als haette der Spieler volle Nachtsicht. Es gibt keine Wirkung,
 * also auch kein Symbol und keinen Eintrag im Inventar.
 *
 * Nach dem Umschalten wird die Neuberechnung selbst angestossen: Mods wie BadOptimizations lassen sie sonst aus,
 * solange sich im Spiel nichts aendert (auf Servern oft minutenlang).
 */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class FullbrightMixin {
    private static final String UPDATE = "extract";

    @Shadow
    private boolean needsUpdate;

    @Unique
    private boolean deucore$applied;

    @Inject(method = UPDATE, at = @At("HEAD"))
    private void deucore$refresh(CallbackInfo ci) {
        boolean on = DeuConfig.get().fullbright;
        if (on == deucore$applied) return;
        deucore$applied = on;
        needsUpdate = true;
    }

    @Redirect(method = UPDATE, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean deucore$hasLight(LocalPlayer player, Holder<MobEffect> effect) {
        return effect == MobEffects.NIGHT_VISION && DeuConfig.get().fullbright || player.hasEffect(effect);
    }

    @Redirect(method = UPDATE, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;nightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float deucore$strength(LivingEntity entity, float partialTick) {
        if (DeuConfig.get().fullbright && !entity.hasEffect(MobEffects.NIGHT_VISION)) return 1f;
        return GameRenderer.nightVisionScale(entity, partialTick);
    }
}
