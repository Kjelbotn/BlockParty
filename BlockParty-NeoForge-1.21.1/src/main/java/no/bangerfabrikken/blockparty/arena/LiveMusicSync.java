package no.bangerfabrikken.blockparty.arena;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Best-effort bridge from the authoritative server-side BlockParty music clock
 * to the public BlockParty Live Worker. Network calls are serialized off-thread;
 * Minecraft's server tick thread is never blocked by HTTP.
 */
final class LiveMusicSync {
    private static final Path CONFIG_FILE = Path.of("config", "blockparty-live.properties");
    private static final Properties CONFIG = loadConfig();
    private static final String API_BASE = System.getProperty(
            "blockparty.live.api",
            System.getenv().getOrDefault("BLOCKPARTY_LIVE_API",
                    CONFIG.getProperty("apiBase", "https://blockparty-live-api.rockthatclock.workers.dev")))
            .replaceAll("/+$", "");
    private static final String CONTROL_TOKEN = System.getProperty(
            "blockparty.live.token",
            System.getenv().getOrDefault("BLOCKPARTY_LIVE_TOKEN",
                    CONFIG.getProperty("controlToken", ""))).trim();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "BlockParty-LiveMusicSync");
        thread.setDaemon(true);
        return thread;
    });

    private static final java.util.concurrent.atomic.AtomicLong EVENT_SEQUENCE = new java.util.concurrent.atomic.AtomicLong();
    private static final java.util.concurrent.atomic.AtomicBoolean WARNED_MISSING_TOKEN = new java.util.concurrent.atomic.AtomicBoolean();

    private LiveMusicSync() { }

    private static Properties loadConfig() {
        Properties properties = new Properties();
        try {
            Files.createDirectories(CONFIG_FILE.getParent());
            if (Files.notExists(CONFIG_FILE)) {
                properties.setProperty("apiBase", "https://blockparty-live-api.rockthatclock.workers.dev");
                properties.setProperty("controlToken", "");
                try (OutputStream output = Files.newOutputStream(CONFIG_FILE)) {
                    properties.store(output,
                            "BlockParty Live settings. Paste the Cloudflare Worker CONTROL_TOKEN as controlToken.");
                }
                BlockPartyMod.LOGGER.info("Created BlockParty Live config at {}", CONFIG_FILE.toAbsolutePath());
            } else {
                try (InputStream input = Files.newInputStream(CONFIG_FILE)) {
                    properties.load(input);
                }
            }
        } catch (IOException exception) {
            BlockPartyMod.LOGGER.error("Could not load BlockParty Live config at {}.", CONFIG_FILE.toAbsolutePath(), exception);
        }
        return properties;
    }

    /**
     * Tell the website which track is coming while the lobby/teleport countdown
     * is still running. PRELOAD never starts playback; it only prepares the
     * browser's media cache ahead of the common match start.
     */
    static void preload(String arenaId, MusicTrackManager.Track track) {
        if (track == null) return;
        JsonObject body = new JsonObject();
        body.addProperty("action", "PRELOAD");
        body.addProperty("arenaId", normalizeArena(arenaId));
        body.addProperty("trackId", track.id());
        body.addProperty("title", track.name());
        body.addProperty("artist", track.artist());
        body.addProperty("durationSeconds", track.durationSeconds());
        send(body, "PRELOAD", arenaId, track.id());
    }

    /** Immediate playback: let Cloudflare timestamp the event when it receives it. */
    static void play(String arenaId, MusicTrackManager.Track track) {
        play(arenaId, track, 0L);
    }

    /** Scheduled playback is reserved for callers that explicitly supply a future epoch timestamp. */
    static void play(String arenaId, MusicTrackManager.Track track, long startAtEpochMillis) {
        if (track == null) return;
        JsonObject body = new JsonObject();
        body.addProperty("action", "PLAY");
        body.addProperty("arenaId", normalizeArena(arenaId));
        body.addProperty("trackId", track.id());
        body.addProperty("title", track.name());
        body.addProperty("artist", track.artist());
        body.addProperty("durationSeconds", track.durationSeconds());
        if (startAtEpochMillis > 0L) body.addProperty("startAt", startAtEpochMillis);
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
            if (WARNED_MISSING_TOKEN.compareAndSet(false, true)) {
                BlockPartyMod.LOGGER.warn("BlockParty Live sync is disabled: add controlToken to {}.",
                        CONFIG_FILE.toAbsolutePath());
            }
            return;
        }
        long sequence = EVENT_SEQUENCE.incrementAndGet();
        EXECUTOR.execute(() -> {
            if (sequence != EVENT_SEQUENCE.get()) return;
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
}
