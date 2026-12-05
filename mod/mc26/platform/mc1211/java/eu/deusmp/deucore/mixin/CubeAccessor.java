package eu.deusmp.deucore.mixin;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Radar-Koepfe bis 1.21.1: die Flaechen eines Quaders sind dort verborgen. */
@Mixin(ModelPart.Cube.class)
public interface CubeAccessor {
    @Accessor("polygons")
    ModelPart.Polygon[] deucore$polygons();
}
