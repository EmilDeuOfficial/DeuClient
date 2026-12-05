package eu.deusmp.deucore.mixin;

import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Hunger-Anzeige: die Erschoepfung hat nicht in jeder Version eine Abfrage. */
@Mixin(FoodData.class)
public interface FoodDataAccessor {
    @Accessor("exhaustionLevel")
    float deucore$exhaustion();
}
