package eu.deusmp.deucore;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;

/** Der Kopf als Teil des Textes, wie Minecraft ihn selbst zeichnet (ab 1.21.9). */
final class ChatHeadStyle {
    private ChatHeadStyle() {}

    static Component head(PlayerInfo player) {
        return Component.empty().append(Component.object(new PlayerSprite(ResolvableProfile.createResolved(player.getProfile()), true))).append(" ");
    }
}
