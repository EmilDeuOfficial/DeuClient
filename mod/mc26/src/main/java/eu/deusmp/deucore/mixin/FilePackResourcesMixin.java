package eu.deusmp.deucore.mixin;

import eu.deusmp.deucore.ServerPacks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Server-Resourcepacks: unveraenderte Dateien des Spiels darin gelten als nicht vorhanden. */
@Mixin(FilePackResources.class)
public abstract class FilePackResourcesMixin {
    @Unique
    private final Map<Identifier, Boolean> deucore$unchanged = new ConcurrentHashMap<>();

    @Unique
    private boolean deucore$skip(PackType type, Identifier id, IoSupplier<InputStream> found) {
        if (type != PackType.CLIENT_RESOURCES || !ServerPacks.isServer((PackResources) (Object) this)) return false;
        Boolean known = deucore$unchanged.get(id);
        if (known != null) return known;
        boolean skip = ServerPacks.unchanged(id, found);
        // die Beschreibung eines geaenderten Bildes gehoert zu diesem Bild, auch wenn sie selbst gleich geblieben ist
        if (skip && id.getPath().endsWith(".png.mcmeta")) {
            Identifier image = Identifier.fromNamespaceAndPath(id.getNamespace(), id.getPath().substring(0, id.getPath().length() - ".mcmeta".length()));
            skip = ((PackResources) (Object) this).getResource(type, image) == null;
        }
        deucore$unchanged.put(id, skip);
        return skip;
    }

    @Inject(method = "getResource(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/server/packs/resources/IoSupplier;",
            at = @At("RETURN"), cancellable = true)
    private void deucore$onlyChanged(PackType type, Identifier id, CallbackInfoReturnable<IoSupplier<InputStream>> cir) {
        IoSupplier<InputStream> found = cir.getReturnValue();
        if (found != null && deucore$skip(type, id, found)) cir.setReturnValue(null);
    }

    @ModifyVariable(method = "listResources", at = @At("HEAD"), argsOnly = true)
    private PackResources.ResourceOutput deucore$listChanged(PackResources.ResourceOutput output, PackType type) {
        if (type != PackType.CLIENT_RESOURCES || !ServerPacks.isServer((PackResources) (Object) this)) return output;
        return (id, found) -> {
            if (!deucore$skip(type, id, found)) output.accept(id, found);
        };
    }
}
