package eu.deusmp.deucore.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Resourcepacks und Datenpakete: die Pfeile auf dem Bild wie in der Serverliste, im Stil des DeuClients. */
@Mixin(targets = "net.minecraft.client.gui.screens.packs.TransferableSelectionList$PackEntry")
public abstract class PackEntryMixin {
    @Redirect(method = "extractContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void deucore$noGrayOverlay(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        // nur der graue Schleier faellt weg; die rote Warnung bei unpassenden Packs bleibt
        if (!DeuConfig.get().customButtons || color != 0xA0909090) g.fill(x1, y1, x2, y2, color);
    }

    @Redirect(method = "extractContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void deucore$sprite(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        String path = sprite.getPath();
        if (!DeuConfig.get().customButtons || !path.startsWith("transferable_list/")) {
            g.blitSprite(pipeline, sprite, x, y, w, h);
            return;
        }
        boolean hover = path.endsWith("highlighted");
        if (path.startsWith("transferable_list/select")) Ui.serverJoin(g, x, y, w, h, hover);
        else if (path.startsWith("transferable_list/unselect")) Ui.packRemove(g, x, y, w, h, hover);
        // Umsortieren sitzt bei den Packs in der rechten Haelfte
        else Ui.serverMove(g, x + w / 2 - 1, y, w, h, path.startsWith("transferable_list/move_up"), hover);
    }
}
