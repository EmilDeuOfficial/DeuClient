package eu.deusmp.deucore;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Schnell beenden (wie die Mod FastQuit): beim Verlassen einer Einzelspielerwelt geht es sofort ins Hauptmenue,
 * die Welt wird im Hintergrund fertig gespeichert. Wer dieselbe Welt gleich wieder oeffnet (oder sie umbenennt,
 * sichert, loescht) und wer das Spiel beendet, wartet, bis sie gespeichert ist.
 */
public final class FastQuit {
    private FastQuit() {}

    private static final boolean REPLACED = FabricLoader.getInstance().isModLoaded("fastquit");
    /** laenger als jedes Speichern dauert; danach wird nicht weiter gewartet */
    private static final long LIMIT_MS = 120_000;

    private record Saving(IntegratedServer server, String world) {}

    private static final List<Saving> SAVING = new CopyOnWriteArrayList<>();

    static void register() {
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> await(null));
    }

    /**
     * Statt der Warteschleife von Minecraft.
     * @return true: nicht warten
     */
    public static boolean release(IntegratedServer server) {
        // beim Beenden des Spiels wie gewohnt warten: danach liefe das Speichern gegen das Ende des Programms
        if (REPLACED || !Minecraft.getInstance().isRunning()) return server.isShutdown();
        if (!server.isShutdown() && SAVING.stream().noneMatch(s -> s.server() == server)) {
            String world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
            SAVING.add(new Saving(server, world));
            DeuCore.LOGGER.info("Welt \"{}\" wird im Hintergrund gespeichert", world);
        }
        return true;
    }

    /** @param world Ordnername der Welt, die gleich benutzt wird; null: auf alle warten */
    public static void await(String world) {
        for (Saving saving : SAVING) {
            if (world != null && !saving.world().equals(world)) continue;
            long end = System.currentTimeMillis() + LIMIT_MS;
            while (!saving.server().isShutdown() && System.currentTimeMillis() < end) {
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            SAVING.remove(saving);
        }
        SAVING.removeIf(s -> s.server().isShutdown());
    }
}
