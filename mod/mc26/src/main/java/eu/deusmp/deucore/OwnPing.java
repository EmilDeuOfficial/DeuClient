package eu.deusmp.deucore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;

/**
 * Misst den eigenen Ping alle 10 Sekunden selbst (mit Minecrafts Ping-Anfrage). Der Server verschickt die Werte
 * der Tab-Liste nur selten; fuer andere Spieler gibt es nur diese.
 */
public final class OwnPing {
    private OwnPing() {}

    private static final long INTERVAL_MS = 10_000;
    private static ClientPacketListener connection;
    private static long nextAt;
    /** Zeitstempel der offenen Anfrage, -1 = keine; die Antwort kommt im Netzwerk-Thread an */
    private static volatile long sent = -1;
    private static volatile int latest = -1;

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    /** jeden Client-Tick */
    static void tick(Minecraft mc) {
        ClientPacketListener current = mc.getConnection();
        if (current != connection) {
            connection = current;
            sent = -1;
            latest = -1;
            nextAt = now() + 2_000;
        }
        if (current == null || mc.level == null || mc.player == null || now() < nextAt) return;
        nextAt = now() + INTERVAL_MS;
        long stamp = now();
        sent = stamp;
        current.send(new ServerboundPingRequestPacket(stamp));
    }

    /** true: Antwort auf unsere Anfrage (die von Minecrafts F3-Diagramm bleiben unberuehrt) */
    public static boolean receive(long time) {
        if (time != sent) return false;
        sent = -1;
        latest = (int) Math.max(0, now() - time);
        return true;
    }

    /** Selbst gemessener Ping, solange es noch keinen gibt der Wert des Servers */
    public static int latency(int fromServer) {
        return latest >= 0 ? latest : fromServer;
    }
}
