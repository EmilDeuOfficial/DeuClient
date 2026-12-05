package eu.deusmp.deucore.mixin;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Radar-Koepfe bis 1.21.1: Menschen und Vierbeiner nennen ihre Kopfteile nur in einer verborgenen Methode. */
@Mixin(AgeableListModel.class)
public interface AgeableListModelAccessor {
    @Invoker("headParts")
    Iterable<ModelPart> deucore$headParts();
}
