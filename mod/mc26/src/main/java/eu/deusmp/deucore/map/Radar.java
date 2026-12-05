package eu.deusmp.deucore.map;

import eu.deusmp.deucore.DeuConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Radar der Karten: Spieler, Monster, Tiere, liegende Gegenstaende und der Rest in der Naehe. Farben wie bei Xaero:
 * Spieler weiss, Wesen gelb (Monster orange), Gegenstaende rot, alles andere lila. Unsichtbare, Schleichende und
 * Zuschauer bleiben verborgen; auf Servern ist das Radar aus, bis man es ausdruecklich erlaubt.
 */
final class Radar {
    /** weiter oben oder unten zeigt das Radar nichts */
    static final int HEIGHT = 32, CAVE_HEIGHT = 12;

    private Radar() {}

    private static final int[] LEVELS = {16, 32, 64, 0};

    /** eingestellter Hoehenbereich ueber Tage, 0 = alle */
    static int levels() {
        return LEVELS[Math.floorMod(DeuConfig.get().radarLevels, LEVELS.length)];
    }

    /** @param player gesetzt bei Spielern: dort wird der Kopf gezeichnet */
    record Blip(double x, double y, double z, int color, Entity entity, AbstractClientPlayer player) {}

    static boolean allowed() {
        return Minecraft.getInstance().getSingleplayerServer() != null || DeuConfig.get().radarServers;
    }

    /**
     * @param levels  nur Wesen bis so viele Bloecke ueber oder unter dem Spieler, 0 = alle
     * @param partial Anteil des laufenden Ticks: die Wesen gleiten, statt zwanzigmal je Sekunde zu springen
     */
    static List<Blip> around(double range, int levels, float partial) {
        Minecraft mc = Minecraft.getInstance();
        List<Blip> found = new ArrayList<>();
        DeuConfig cfg = DeuConfig.get();
        if (mc.level == null || mc.player == null || !allowed()) return found;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || entity.isInvisible() || entity.isSpectator()) continue;
            if (Math.abs(entity.getX() - mc.player.getX()) > range || Math.abs(entity.getZ() - mc.player.getZ()) > range
                    || levels > 0 && Math.abs(entity.getY() - mc.player.getY()) > levels) continue;
            int color;
            AbstractClientPlayer head = null;
            if (entity instanceof AbstractClientPlayer other) {
                if (!cfg.radarPlayers || other.isShiftKeyDown()) continue;
                color = 0xFFFFFFFF;
                head = other;
            } else if (entity instanceof Enemy) {
                if (!cfg.radarHostile) continue;
                color = 0xFFFF9A2E;
            } else if (entity instanceof Mob) {
                if (!cfg.radarAnimals) continue;
                color = 0xFFFFE14D;
            } else if (entity instanceof ItemEntity) {
                if (!cfg.radarItems) continue;
                color = 0xFFFF4D4D;
            } else {
                if (!cfg.radarOther) continue;
                color = 0xFFB06BFF;
            }
            Vec3 at = entity.getPosition(partial);
            found.add(new Blip(at.x, at.y, at.z, color, entity, head));
        }
        return found;
    }
}
