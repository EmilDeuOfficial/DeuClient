package eu.deusmp.deucore.cosmetics;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;

import java.util.concurrent.ThreadLocalRandom;

/** Partikel der Owner-Aura: Glutspiralen, rote Funken und dunkler Rauch, die um den Spieler schweben. */
public final class AuraParticles {
    private AuraParticles() {}

    private static int ticks;

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused() || ++ticks % 2 != 0) return;
        for (Player player : mc.level.players()) {
            if (player.isInvisible() || player.isSpectator() || !Cosmetics.isOwner(player.getUUID())) continue;
            Cosmetics.Loadout l = Cosmetics.loadoutFor(player.getUUID());
            if (!Cosmetics.OWNER_ITEM.equals(l.wings()) && !Cosmetics.OWNER_ITEM.equals(l.cape())) continue;
            // in der Ich-Perspektive nur unterhalb der Augen und weiter aussen, damit nichts vor der Kamera haengt
            boolean ownView = player == mc.player && mc.options.getCameraType().isFirstPerson();
            double top = ownView ? 0.9 : 2.1;
            double out = ownView ? 1.0 : 0.75;
            ThreadLocalRandom r = ThreadLocalRandom.current();
            // zwei Glutspiralen, die um den Spieler nach oben steigen
            for (int i = 0; i < 2; i++) {
                double a = ticks * 0.17 + i * Math.PI;
                double h = ((ticks * 0.022 + i * 0.5) % 1.0) * top;
                // die zweite Spirale laeuft weiter aussen, beide atmen vor und zurueck
                double reach = out + i * 0.6 + Math.sin(ticks * 0.06 + i * 2.1) * 0.25;
                mc.level.addParticle(ParticleTypes.SMALL_FLAME, player.getX() + Math.cos(a) * reach, player.getY() + 0.1 + h,
                        player.getZ() + Math.sin(a) * reach, 0, 0.004, 0);
            }
            // schwebende rote Funken und dunkler Rauch rundherum
            for (int i = 0; i < 3; i++) {
                double a = r.nextDouble(Math.PI * 2);
                double radius = (ownView ? out : 0.5) + r.nextDouble(1.8);
                mc.level.addParticle(ParticleTypes.CRIMSON_SPORE, player.getX() + Math.cos(a) * radius, player.getY() + r.nextDouble(0.1, top),
                        player.getZ() + Math.sin(a) * radius, 0, 0, 0);
            }
            if (ownView) continue;
            double a = r.nextDouble(Math.PI * 2);
            double smoke = r.nextDouble(0.5, 1.5);
            mc.level.addParticle(ParticleTypes.SMOKE, player.getX() + Math.cos(a) * smoke, player.getY() + r.nextDouble(0.4, 1.7),
                    player.getZ() + Math.sin(a) * smoke, 0, 0.008, 0);
        }
    }
}
