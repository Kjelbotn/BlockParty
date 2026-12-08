package no.bangerfabrikken.blockparty;

import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import no.bangerfabrikken.blockparty.arena.Arena;
import no.bangerfabrikken.blockparty.arena.ArenaManager;
import no.bangerfabrikken.blockparty.arena.MusicTrackManager;
import org.slf4j.Logger;

import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.Properties;

public final class ServerTelemetrySync {
    private static final Logger LOGGER = BlockPartyMod.LOGGER;
    private static final String DEFAULT_ENDPOINT = "https://blockparty-live-api.rockthatclock.workers.dev/internal/telemetry";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final int SEND_INTERVAL_TICKS = 100;
    private static int ticks;
    private static long tickStartedAtNanos;
    private static final double[] TICK_TIMES_MS = new double[100];
    private static int tickTimeSamples;
    private static int tickTimeIndex;
    private static double averageMspt = 0.0;
    private static boolean configWarningLogged;
    private static boolean requestWarningLogged;
    private static String cachedEndpoint;
    private static String cachedToken;

    private ServerTelemetrySync() {}

    public static void beginTick() {
        tickStartedAtNanos = System.nanoTime();
    }

    public static void tick(MinecraftServer server) {
        if (tickStartedAtNanos != 0L) {
            double durationMs = Math.max(0.0, (System.nanoTime() - tickStartedAtNanos) / 1_000_000.0);
            TICK_TIMES_MS[tickTimeIndex] = durationMs;
            tickTimeIndex = (tickTimeIndex + 1) % TICK_TIMES_MS.length;
            tickTimeSamples = Math.min(TICK_TIMES_MS.length, tickTimeSamples + 1);
            double total = 0.0;
            for (int i = 0; i < tickTimeSamples; i++) total += TICK_TIMES_MS[i];
            averageMspt = total / tickTimeSamples;
        }
        if (++ticks < SEND_INTERVAL_TICKS) return;
        ticks = 0;
        Config config = loadConfig();
        if (config.token().isBlank()) {
            if (!configWarningLogged) {
                LOGGER.warn("BlockParty server telemetry is disabled. Set BLOCKPARTY_TELEMETRY_TOKEN or config/blockparty-telemetry.properties.");
                configWarningLogged = true;
            }
            return;
        }

        JsonObject payload = createPayload(server);
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(config.endpoint()))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", "Bearer " + config.token())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();
        } catch (Exception error) {
            if (!requestWarningLogged) {
                LOGGER.warn("Invalid BlockParty telemetry endpoint: {}", error.getMessage());
                requestWarningLogged = true;
            }
            return;
        }

        HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        LOGGER.debug("BlockParty telemetry returned HTTP {}", response.statusCode());
                    } else {
                        requestWarningLogged = false;
                    }
                })
                .exceptionally(error -> {
                    LOGGER.debug("BlockParty telemetry request failed: {}", error.getMessage());
                    return null;
                });
    }

    private static JsonObject createPayload(MinecraftServer server) {
        JsonObject json = new JsonObject();
        double mspt = Math.max(0.0, averageMspt);
        json.addProperty("mspt", round(mspt, 2));
        // A healthy server is capped at 20 TPS; tick processing above 50 ms lowers TPS.
        json.addProperty("tps", round(mspt <= 50.0 ? 20.0 : Math.min(20.0, 1000.0 / mspt), 2));

        Runtime runtime = Runtime.getRuntime();
        json.addProperty("memoryUsedMb", Math.max(0L, Math.round((runtime.totalMemory() - runtime.freeMemory()) / 1048576.0)));
        json.addProperty("memoryMaxMb", Math.max(0L, Math.round(runtime.maxMemory() / 1048576.0)));

        Double cpu = readProcessCpu();
        if (cpu == null) json.add("cpuPercent", null);
        else json.addProperty("cpuPercent", round(cpu, 1));

        Arena active = ArenaManager.get().getAll().stream()
                .filter(Arena::isRunning)
                .max(Comparator.comparingInt(Arena::getPlayerCount))
                .orElse(null);
        if (active == null) {
            json.add("arenaId", null);
            json.add("round", null);
            json.add("phase", null);
            json.add("trackTitle", null);
            json.add("trackArtist", null);
            json.addProperty("trackStatus", "idle");
        } else {
            json.addProperty("arenaId", active.getId());
            json.addProperty("round", active.getRound());
            json.addProperty("phase", active.getPhase().name().toLowerCase(java.util.Locale.ROOT));
            MusicTrackManager.Track track = active.getActiveMusicTrack();
            if (track == null) {
                json.add("trackTitle", null);
                json.add("trackArtist", null);
                json.addProperty("trackStatus", "idle");
            } else {
                json.addProperty("trackTitle", track.name());
                json.addProperty("trackArtist", track.artist());
                json.addProperty("trackStatus", active.isMusicPaused() ? "paused" : "playing");
            }
        }
        return json;
    }

    private static Double readProcessCpu() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean processBean) {
            double load = processBean.getProcessCpuLoad();
            if (Double.isFinite(load) && load >= 0.0) return Math.min(100.0, load * 100.0);
        }
        return null;
    }

    private static double round(double value, int decimals) {
        double scale = Math.pow(10.0, decimals);
        return Math.round(value * scale) / scale;
    }

    private static Config loadConfig() {
        if (cachedEndpoint != null && cachedToken != null) return new Config(cachedEndpoint, cachedToken);
        String endpoint = System.getenv().getOrDefault("BLOCKPARTY_TELEMETRY_ENDPOINT", DEFAULT_ENDPOINT).trim();
        String token = System.getenv().getOrDefault("BLOCKPARTY_TELEMETRY_TOKEN", "").trim();
        Path file = FMLPaths.CONFIGDIR.get().resolve("blockparty-telemetry.properties");
        if (Files.isRegularFile(file)) {
            Properties properties = new Properties();
            try (InputStream input = Files.newInputStream(file)) {
                properties.load(input);
                endpoint = properties.getProperty("endpoint", endpoint).trim();
                token = properties.getProperty("token", token).trim();
            } catch (Exception error) {
                LOGGER.warn("Could not read BlockParty telemetry config: {}", error.getMessage());
            }
        }
        cachedEndpoint = endpoint;
        cachedToken = token;
        return new Config(endpoint, token);
    }

    private record Config(String endpoint, String token) {}
}
