package no.bangerfabrikken.blockparty.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Best-effort bridge from the authoritative server-side BlockParty music clock
 * to the public BlockParty Live Worker. Network calls are serialized off-thread;
 * Minecraft's server tick thread is never blocked by HTTP.
 */
final class LiveMusicSync {
    private static final String API_BASE = System.getProperty(
            "blockparty.live.api",
            System.getenv().getOrDefault("BLOCKPARTY_LIVE_API",
                    "https://blockparty-live-api.rockthatclock.workers.dev"));
    private static final String CONTROL_TOKEN = System.getProperty(
            "blockparty.live.token",
            System.getenv().getOrDefault("BLOCKPARTY_LIVE_TOKEN", ""));
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "BlockParty-LiveMusicSync");
        thread.setDaemon(true);
        return thread;
    });

    private static String lastArena;
    private static String lastTrackId;
    private static String lastAction;
    private static boolean warnedMissingToken;

    private LiveMusicSync() { }

    static void play(String arenaId, MusicTrackManager.Track track) {
        if (track == null) return;
        JsonObject body = new JsonObject();
        body.addProperty("action", "PLAY");
        body.addProperty("arenaId", normalizeArena(arenaId));
        body.addProperty("trackId", track.id());
        body.addProperty("title", track.name());
        body.addProperty("artist", track.artist());
        body.addProperty("durationSeconds", track.durationSeconds());
        send(body, "PLAY", arenaId, track.id());
    }

    static void pause(String arenaId) {
        sendAction(arenaId, "PAUSE");
    }

    static void resume(String arenaId) {
        sendAction(arenaId, "RESUME");
    }

    static void stop(String arenaId) {
        sendAction(arenaId, "STOP");
    }

    private static void sendAction(String arenaId, String action) {
        JsonObject body = new JsonObject();
        body.addProperty("action", action);
        body.addProperty("arenaId", normalizeArena(arenaId));
        send(body, action, arenaId, null);
    }

    private static String normalizeArena(String arenaId) {
        return "xmas".equalsIgnoreCase(arenaId) ? "xmas" : "new";
    }

    private static void send(JsonObject body, String action, String arenaId, String trackId) {
        if (CONTROL_TOKEN.isBlank()) {
            if (!warnedMissingToken) {
                warnedMissingToken = true;
                BlockPartyMod.LOGGER.warn("BlockParty Live sync is disabled: set BLOCKPARTY_LIVE_TOKEN on the server.");
            }
            return;
        }
        synchronized (LiveMusicSync.class) {
            if (action.equals(lastAction) && normalizeArena(arenaId).equals(lastArena)
                    && (trackId == null || trackId.equals(lastTrackId))) {
                return;
            }
            lastAction = action;
            lastArena = normalizeArena(arenaId);
            if (trackId != null) lastTrackId = trackId;
        }

        EXECUTOR.execute(() -> {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(API_BASE + "/control"))
                        .timeout(Duration.ofSeconds(5))
                        .header("Authorization", "Bearer " + CONTROL_TOKEN)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = HTTP.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IOException("HTTP " + response.statusCode() + ": " + response.body());
                }
                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                if (json.has("success") && !json.get("success").getAsBoolean()) {
                    throw new IOException("Worker rejected " + action + ": " + response.body());
                }
            } catch (Exception exception) {
                BlockPartyMod.LOGGER.error("Could not sync BlockParty {} music event to Live for arena '{}'.",
                        action, normalizeArena(arenaId), exception);
            }
        });
    }

    static synchronized void resetArena(String arenaId) {
        String normalized = normalizeArena(arenaId);
        if (normalized.equals(lastArena)) {
            lastAction = null;
            lastTrackId = null;
            lastArena = null;
        }
    }
}
