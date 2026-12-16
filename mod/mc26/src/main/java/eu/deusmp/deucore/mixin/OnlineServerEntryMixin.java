package eu.deusmp.deucore.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import eu.deusmp.deucore.ClientFont;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.screen.Ui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Serverliste: gruener runder Start-Knopf und Pfeile zum Umsortieren im Stil des DeuClients statt der grauen Grafiken. */
@Mixin(targets = "net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$OnlineServerEntry")
public abstract class OnlineServerEntryMixin {
    @Redirect(method = "extractContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private void deucore$noGrayOverlay(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        if (!DeuConfig.get().customButtons) g.fill(x1, y1, x2, y2, color);
    }

    @Redirect(method = "extractContent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void deucore$sprite(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        String path = sprite.getPath();
        boolean up = path.startsWith("server_list/move_up");
        boolean ours = path.startsWith("server_list/join") || up || path.startsWith("server_list/move_down");
        if (!DeuConfig.get().customButtons || !ours) {
            g.blitSprite(pipeline, sprite, x, y, w, h);
        } else if (path.startsWith("server_list/join")) {
            Ui.serverJoin(g, x, y, w, h, path.contains("highlighted"));
        } else {
            Ui.serverMove(g, x, y, w, h, up, path.contains("highlighted"));
        }
    }

    /** MOTD in der Minecraft-Schrift (siehe ClientFont.motd): die Leerzeichen zum Zentrieren passen nur zu deren Breiten */
    @Redirect(method = "extractContent", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/client/multiplayer/ServerData;motd:Lnet/minecraft/network/chat/Component;"))
    private Component deucore$motd(ServerData data) {
        return ClientFont.motd(data.motd);
    }
}
