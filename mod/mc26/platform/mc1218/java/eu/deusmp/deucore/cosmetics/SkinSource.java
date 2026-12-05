package eu.deusmp.deucore.cosmetics;

import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** Woher der Skin eines Spielers kommt (bis 1.21.8). */
public final class SkinSource {
    private SkinSource() {}

    public static ResourceLocation texture(PlayerSkin skin) {
        return skin.texture();
    }

    /** @return die Adresse eines geladenen Skins, bei mitgelieferten null */
    public static String url(PlayerSkin skin) {
        return skin.textureUrl();
    }

    public static SkinLayers.Mesh mesh(PlayerSkin skin) {
        return SkinLayers.get(skin.textureUrl(), skin.texture(), skin.model() == PlayerSkin.Model.SLIM);
    }
}
