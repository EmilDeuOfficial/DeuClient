package eu.deusmp.deucore.cosmetics;

import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** Woher der Skin eines Spielers kommt (ab 1.21.9). */
public final class SkinSource {
    private SkinSource() {}

    public static Identifier texture(PlayerSkin skin) {
        return skin.body().texturePath();
    }

    /** @return die Adresse eines geladenen Skins, bei mitgelieferten null */
    public static String url(PlayerSkin skin) {
        return skin.body() instanceof ClientAsset.DownloadedTexture downloaded ? downloaded.url() : null;
    }

    public static SkinLayers.Mesh mesh(PlayerSkin skin) {
        String url = skin.body() instanceof ClientAsset.DownloadedTexture downloaded ? downloaded.url() : null;
        return SkinLayers.get(url, skin.body().texturePath(), skin.model() == PlayerModelType.SLIM);
    }
}
