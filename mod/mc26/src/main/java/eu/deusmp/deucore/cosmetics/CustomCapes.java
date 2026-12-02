package eu.deusmp.deucore.cosmetics;

import com.mojang.blaze3d.platform.NativeImage;
import eu.deusmp.deucore.DeuCore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * Eigene Capes aus dem Launcher-Shop.
 *  - eigenes Cape: config/deucore/custom_cape.png (legt der Launcher beim "Anlegen" ab)
 *  - Capes anderer Deu-Spieler: kommen als PNG vom Online-Dienst oder über DeuBridge (deucore:cape_data)
 * Alle werden als dynamische Texturen registriert und von Minecrafts Cape-/Elytra-Darstellung genutzt.
 */
public final class CustomCapes {
    private CustomCapes() {}

    /** Obergrenze fuer die Uebertragung an andere Spieler; das eigene Cape darf groesser (HD) sein */
    public static final int MAX_BYTES = 16 * 1024;
    private static final long LOCAL_MAX_BYTES = 8L * 1024 * 1024;
    public static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("deucore").resolve("custom_cape.png");
    private static final Identifier SELF = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "dynamic/cape/self");

    static {
        migrateLegacyFile();
    }

    /** Uebernimmt ein altes config/divinecore/custom_cape.png einmalig nach config/deucore/ (kopieren, nie ueberschreiben). */
    private static void migrateLegacyFile() {
        try {
            Path legacy = FabricLoader.getInstance().getConfigDir().resolve("divinecore").resolve("custom_cape.png");
            if (!Files.exists(FILE) && Files.exists(legacy)) {
                Files.createDirectories(FILE.getParent());
                Files.copy(legacy, FILE);
                DeuCore.LOGGER.info("Eigenes Cape von config/divinecore nach config/deucore uebernommen");
            }
        } catch (Exception e) {
            DeuCore.LOGGER.warn("Altes eigenes Cape konnte nicht uebernommen werden", e);
        }
    }

    private static long loadedStamp = -1;
    private static boolean selfLoaded;
    private static final Map<UUID, Identifier> REMOTE = new ConcurrentHashMap<>();

    /** Eigenes Cape (lädt bei Änderung der Datei neu); null, wenn keins vorhanden */
    public static Identifier self() {
        try {
            if (!Files.exists(FILE) || Files.size(FILE) > LOCAL_MAX_BYTES) return null;
            long stamp = Files.getLastModifiedTime(FILE).toMillis();
            if (stamp != loadedStamp) {
                loadedStamp = stamp;
                selfLoaded = register(SELF, Files.readAllBytes(FILE));
            }
            return selfLoaded ? SELF : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Eigenes Cape zum Teilen mit anderen: hoechstens 16 KB, groessere werden dafuer verkleinert; null = keins */
    public static byte[] selfBytes() {
        try {
            if (!Files.exists(FILE) || Files.size(FILE) > LOCAL_MAX_BYTES) return null;
            byte[] png = Files.readAllBytes(FILE);
            if (!hasCapeSize(png)) return null;
            return png.length <= MAX_BYTES ? png : shrink(png);
        } catch (Exception e) {
            DeuCore.LOGGER.debug("Eigenes Cape kann nicht geteilt werden", e);
            return null;
        }
    }

    /** Aenderungszeit der eigenen Cape-Datei, 0 = keine */
    public static long selfStamp() {
        try {
            return Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Halbiert die Aufloesung (hoechstens ab 512×256), bis das PNG in die Obergrenze passt */
    private static byte[] shrink(byte[] png) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        if (image == null) return null;
        for (int width = 512; width >= 64; width /= 2) {
            if (width > image.getWidth()) continue;
            // in Halbschritten verkleinern, sonst gehen feine Linien verloren
            BufferedImage small = image;
            do {
                int next = Math.max(width, small.getWidth() / 2);
                BufferedImage step = new BufferedImage(next, next / 2, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = step.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(small, 0, 0, next, next / 2, null);
                g.dispose();
                small = step;
            } while (small.getWidth() > width);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(small, "png", out);
            if (out.size() <= MAX_BYTES) return out.toByteArray();
        }
        return null;
    }

    /** PNG-Kopf pruefen, bevor das Bild entpackt wird: 64×32 oder ein Vielfaches davon (HD bis 2048×1024) */
    private static boolean hasCapeSize(byte[] png) {
        if (png.length < 24 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return false;
        ByteBuffer header = ByteBuffer.wrap(png, 16, 8);
        int width = header.getInt(), height = header.getInt();
        return width >= 64 && width <= 2048 && width % 64 == 0 && height == width / 2;
    }

    public static Identifier remote(UUID uuid) {
        return REMOTE.get(uuid);
    }

    /** Cape eines anderen Spielers empfangen (läuft auf dem Render-Thread) */
    public static void receive(UUID uuid, byte[] png) {
        if (png.length == 0 || png.length > MAX_BYTES) return;
        Minecraft.getInstance().execute(() -> {
            Identifier id = Identifier.fromNamespaceAndPath(DeuCore.MOD_ID, "dynamic/cape/" + uuid.toString().replace("-", ""));
            if (register(id, png)) REMOTE.put(uuid, id);
        });
    }

    public static void clearRemote() {
        REMOTE.clear();
    }

    /** Nur echte Cape-Groessen annehmen */
    private static boolean register(Identifier id, byte[] png) {
        try {
            if (!hasCapeSize(png)) return false;
            // ueber einen Strom lesen: read(byte[]) legt bei aelteren Versionen alles auf den kleinen LWJGL-Stapel (HD-Capes: Absturz)
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
            return true;
        } catch (Exception e) {
            DeuCore.LOGGER.debug("Cape konnte nicht geladen werden", e);
            return false;
        }
    }
}
