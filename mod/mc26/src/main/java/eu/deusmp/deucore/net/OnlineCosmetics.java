package eu.deusmp.deucore.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.deusmp.deucore.DeuConfig;
import eu.deusmp.deucore.DeuCore;
import eu.deusmp.deucore.cosmetics.Cosmetics;
import eu.deusmp.deucore.cosmetics.CustomCapes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Online-Cosmetics: Logo, Fluegel und Capes anderer DeuClient-Spieler auf jedem Server
 * (Dienst in server/cosmetics, Adresse in assets/deucore/online.json; leer = ausgeschaltet).
 *
 * Solange man in einer Welt ist, meldet der Client eine Aenderung seiner Auswahl sofort, fragt alle zwei Sekunden
 * nach den Spielern in Sichtweite und seltener nach dem Rest der Tab-Liste.
 * Angemeldet wird wie bei einem Minecraft-Server: joinServer bei Mojang mit einer eigenen Kennung, der Dienst
 * laesst sich das von Mojang bestaetigen. Das Zugangstoken geht nur an Mojang, nie an den Dienst.
 * Ist "Online-Cosmetics" aus, wird nichts gesendet und der eigene Eintrag geloescht.
 */
public final class OnlineCosmetics {
    private OnlineCosmetics() {}

    /** Spieler in Sichtweite so oft neu abfragen, damit neue Cosmetics und Groessen gleich erscheinen */
    private static final long NEAR_MS = 2_000;
    /** alle Spieler der Tab-Liste so oft neu abfragen */
    private static final long QUERY_MS = 60_000;
    /** neue Spieler fruehestens so lange nach der letzten Abfrage */
    private static final long NEW_MS = 4_000;
    /** eigene Auswahl mindestens so oft melden (der Dienst vergisst nach 8 Minuten) */
    private static final long HEARTBEAT_MS = 180_000;
    /** nach dem Betreten einer Welt kurz warten, damit die Anmeldung am Server abgeschlossen ist */
    private static final long SETTLE_MS = 5_000;
    private static final long SIGN_IN_MS = 5 * 60 * 60_000;
    private static final int QUERY_LIMIT = 200;

    private static final String SERVICE = readService();
    /** Testdienst auf dem eigenen Rechner (server/cosmetics/local.mjs) */
    private static final boolean LOCAL = SERVICE.startsWith("http://");

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "DeuClient-Online");
        t.setDaemon(true);
        return t;
    });
    private static volatile boolean busy;
    private static volatile long retryAt;

    // ---- nur im Hintergrund-Thread
    private static HttpClient http;
    private static String token;
    private static long tokenUntil;
    private static String sentCape = "";
    private static int failures;
    private static final Map<UUID, String> capeHashes = new HashMap<>();
    /** wann ein Cape (Spieler und Pruefsumme) zuletzt geholt wurde: dasselbe nicht bei jeder Abfrage noch einmal */
    private static final Map<String, Long> capeTried = new ConcurrentHashMap<>();
    /** zuletzt gemeldeter Fehler bzw. Spielerzahl, damit das Protokoll nur Aenderungen zeigt */
    private static String lastError = "";
    private static int lastFound = -1;

    // ---- nur im Render-Thread (die "sent"-Werte setzt der Hintergrund-Thread)
    private static ClientPacketListener connection;
    private static final Set<UUID> asked = new HashSet<>();
    private static long joinedAt, fullAt, askedAt, nearAt;
    private static volatile String sentState = "";
    private static volatile long sentAt;
    /** beim Dienst steht ein eigener Eintrag */
    private static volatile boolean published;
    private static int ticks;

    private record Mine(String cape, String wings, boolean elytraWings, int scale, boolean aura, String state) {}

    /** Ist ein Dienst eingerichtet? */
    public static boolean available() {
        return !SERVICE.isEmpty();
    }

    /** Adresse des Dienstes ohne Schraegstrich am Ende (leer = keiner eingerichtet) */
    public static String serviceUrl() {
        return SERVICE;
    }

    private static String readService() {
        String url = System.getProperty("deuclient.service", "");
        if (url.isEmpty()) {
            try (InputStream in = DeuCore.class.getResourceAsStream("/assets/deucore/online.json")) {
                if (in != null) {
                    url = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().get("url").getAsString();
                }
            } catch (Exception e) {
                DeuCore.LOGGER.warn("Adresse des Online-Dienstes ist nicht lesbar: {}", e.toString());
            }
        }
        url = url.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        // verschluesselt, ausser beim Testdienst auf dem eigenen Rechner
        boolean ok = url.startsWith("https://") || url.matches("http://(127\\.0\\.0\\.1|localhost)(:\\d+)?");
        return ok ? url : "";
    }

    /** Wird jeden Client-Tick aufgerufen, handelt zweimal je Sekunde */
    public static void tick(Minecraft mc) {
        if (!available() || ++ticks % 10 != 0) return;
        DeuConfig cfg = DeuConfig.get();
        long now = System.currentTimeMillis();
        if (!cfg.onlineCosmetics) {
            if (!asked.isEmpty()) {
                asked.clear();
                Cosmetics.clearOnline();
            }
            if (published && !busy && now >= retryAt) run(() -> {
                signIn(mc);
                request("DELETE", "/me", null);
                published = false;
                sentState = "";
                sentCape = "";
            });
            return;
        }
        ClientPacketListener current = mc.getConnection();
        if (current != connection) {
            connection = current;
            joinedAt = now;
            fullAt = 0;
            askedAt = 0;
            nearAt = 0;
            capeTried.clear();
            asked.clear();
            Cosmetics.clearOnline();
        }
        if (current == null || mc.level == null || mc.player == null || now - joinedAt < SETTLE_MS || busy || now < retryAt) return;

        Mine mine = mine(cfg);
        boolean publish = !mine.state().equals(sentState) || now - sentAt >= HEARTBEAT_MS;
        Set<UUID> online = new HashSet<>();
        UUID self = mc.getUser().getProfileId();
        for (PlayerInfo info : current.getOnlinePlayers()) {
            UUID id = info.getProfile().id();
            // nur echte Konten (Version 4); NPCs und Offline-Server haben andere Kennungen
            if (!id.equals(self) && (id.version() == 4 || LOCAL)) online.add(id);
        }
        boolean all = now - fullAt >= QUERY_MS;
        Set<UUID> wanted = new LinkedHashSet<>(online);
        if (!all) {
            wanted.removeAll(asked);
            if (now - askedAt < NEW_MS) wanted.clear();
        }
        if (!wanted.isEmpty()) {
            askedAt = now;
            if (all) fullAt = now;
        }
        if (now - nearAt >= NEAR_MS) {
            for (var other : mc.level.players()) {
                UUID id = other.getUUID();
                if (!id.equals(self) && (id.version() == 4 || LOCAL)) wanted.add(id);
            }
            nearAt = now;
        }
        if (!publish && wanted.isEmpty()) return;
        List<UUID> query = new ArrayList<>(wanted);
        // nur die grossen Abfragen im Protokoll zaehlen, sonst wechselt die Zahl alle zwei Sekunden
        boolean report = all;

        run(() -> {
            signIn(mc);
            if (publish) publish(mine);
            if (!query.isEmpty()) {
                Map<UUID, Cosmetics.Online> found = query(query, report);
                mc.execute(() -> {
                    if (connection != current || !DeuConfig.get().onlineCosmetics) return;
                    for (UUID id : query) {
                        Cosmetics.Online player = found.get(id);
                        if (player == null) Cosmetics.removeOnline(id);
                        else Cosmetics.setOnline(id, player);
                        asked.add(id);
                    }
                });
            }
        });
    }

    private static Mine mine(DeuConfig cfg) {
        String cape = cfg.showCosmetics && cfg.cape != null ? cfg.cape : "";
        String wings = cfg.showCosmetics && cfg.wings != null ? cfg.wings : "";
        int scale = Math.round(cfg.wingScale * 100f);
        long stamp = "custom".equals(cape) ? CustomCapes.selfStamp() : 0;
        return new Mine(cape, wings, cfg.elytraWings, scale, cfg.auraParticles,
                cape + "|" + wings + "|" + cfg.elytraWings + "|" + scale + "|" + cfg.auraParticles + "|" + stamp);
    }

    private interface Job {
        void run() throws Exception;
    }

    /** Fuehrt eine Anfrage im Hintergrund aus; bei Fehlern wird die Pause bis zum naechsten Versuch laenger */
    private static void run(Job job) {
        busy = true;
        WORKER.execute(() -> {
            try {
                job.run();
                failures = 0;
                lastError = "";
            } catch (Exception e) {
                retryAt = System.currentTimeMillis() + Math.min(600_000L, 15_000L << Math.min(failures++, 6));
                String error = describe(e);
                if (!error.equals(lastError)) DeuCore.LOGGER.warn("Online-Cosmetics: {}", error);
                lastError = error;
            } finally {
                busy = false;
            }
        });
    }

    private static void signIn(Minecraft mc) throws Exception {
        if (token != null && System.currentTimeMillis() < tokenUntil) return;
        byte[] random = new byte[16];
        new SecureRandom().nextBytes(random);
        String nonce = HexFormat.of().formatHex(random);
        // Mojang nimmt nur Kennungen im Format echter Server an; der Dienst bildet sie aus der Zufallszahl genauso
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(("deuclient:" + nonce).getBytes(StandardCharsets.US_ASCII));
        String serverId = new BigInteger(Arrays.copyOf(digest, 20)).toString(16);
        try {
            mc.services().sessionService().joinServer(mc.getUser().getProfileId(), mc.getUser().getAccessToken(), serverId);
        } catch (Exception e) {
            // der Testdienst fragt nicht bei Mojang nach
            if (!LOCAL) throw new IOException("Anmeldung bei Mojang abgelehnt: " + describe(e), e);
        }
        JsonObject body = new JsonObject();
        body.addProperty("name", mc.getUser().getName());
        body.addProperty("nonce", nonce);
        token = null;
        token = json(request("POST", "/auth", body)).get("token").getAsString();
        tokenUntil = System.currentTimeMillis() + SIGN_IN_MS;
        DeuCore.LOGGER.info("Online-Cosmetics: angemeldet");
    }

    /** Fehler mit allen Ursachen in einer Zeile */
    private static String describe(Throwable error) {
        StringBuilder text = new StringBuilder();
        for (Throwable t = error; t != null && text.length() < 600; t = t.getCause()) {
            if (!text.isEmpty()) text.append(" <- ");
            text.append(t.getClass().getSimpleName()).append(": ").append(t.getMessage());
        }
        return text.toString();
    }

    private static void publish(Mine mine) throws Exception {
        if ("custom".equals(mine.cape())) {
            byte[] png = CustomCapes.selfBytes();
            if (png != null) {
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(png));
                if (!hash.equals(sentCape)) {
                    send("PUT", "/me/cape", HttpRequest.BodyPublishers.ofByteArray(png), "image/png");
                    sentCape = hash;
                }
            }
        }
        JsonObject body = new JsonObject();
        body.addProperty("cape", mine.cape());
        body.addProperty("wings", mine.wings());
        body.addProperty("elytraWings", mine.elytraWings());
        body.addProperty("wingScale", mine.scale());
        body.addProperty("aura", mine.aura());
        request("PUT", "/me", body);
        if (!published) DeuCore.LOGGER.info("Online-Cosmetics: eigene Auswahl gemeldet");
        published = true;
        sentState = mine.state();
        sentAt = System.currentTimeMillis();
    }

    private static Map<UUID, Cosmetics.Online> query(List<UUID> uuids, boolean report) throws Exception {
        Map<UUID, Cosmetics.Online> found = new HashMap<>();
        for (int from = 0; from < uuids.size(); from += QUERY_LIMIT) {
            JsonArray ids = new JsonArray();
            uuids.subList(from, Math.min(uuids.size(), from + QUERY_LIMIT)).forEach(id -> ids.add(id.toString()));
            JsonObject body = new JsonObject();
            body.add("uuids", ids);
            for (JsonElement element : json(request("POST", "/players", body)).getAsJsonArray("players")) {
                JsonObject p = element.getAsJsonObject();
                UUID id = UUID.fromString(p.get("uuid").getAsString());
                String cape = p.get("cape").getAsString();
                found.put(id, new Cosmetics.Online(new Cosmetics.Loadout(cape, p.get("wings").getAsString()),
                        p.get("elytraWings").getAsBoolean(), Math.max(50, Math.min(150, p.get("wingScale").getAsInt())) / 100f,
                        !p.has("aura") || p.get("aura").getAsBoolean())); // aelterer Dienst kennt das Feld nicht: an
                String hash = p.get("capeHash").getAsString();
                if ("custom".equals(cape) && !hash.isEmpty() && (CustomCapes.remote(id) == null || !hash.equals(capeHashes.get(id)))) {
                    loadCape(id, hash);
                }
            }
        }
        if (report) {
            if (found.size() != lastFound) DeuCore.LOGGER.info("Online-Cosmetics: {} von {} abgefragten Spielern nutzen den DeuClient", found.size(), uuids.size());
            lastFound = found.size();
        }
        return found;
    }

    /** Eigenes Cape eines anderen Spielers holen; klappt das nicht, bleibt er ohne Cape */
    private static void loadCape(UUID id, String hash) {
        long now = System.currentTimeMillis();
        String key = id + ":" + hash;
        if (now - capeTried.getOrDefault(key, 0L) < QUERY_MS) return;
        capeTried.put(key, now);
        try {
            CustomCapes.receive(id, request("GET", "/cape/" + id, null));
            capeHashes.put(id, hash);
        } catch (Exception e) {
            DeuCore.LOGGER.debug("Cape von {} nicht geladen: {}", id, e.toString());
        }
    }

    private static JsonObject json(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static byte[] request(String method, String path, JsonObject body) throws Exception {
        return body == null ? send(method, path, HttpRequest.BodyPublishers.noBody(), null)
                : send(method, path, HttpRequest.BodyPublishers.ofString(body.toString()), "application/json");
    }

    private static byte[] send(String method, String path, HttpRequest.BodyPublisher body, String type) throws Exception {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(SERVICE + path))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "DeuClient")
                .method(method, body);
        if (type != null) request.header("Content-Type", type);
        if (token != null) request.header("Authorization", "Bearer " + token);
        HttpResponse<byte[]> answer = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        if (answer.statusCode() == 401) token = null; // abgelaufen: beim naechsten Versuch neu anmelden
        if (answer.statusCode() != 200) throw new IOException(method + " " + path + " -> " + answer.statusCode());
        return answer.body();
    }
}
