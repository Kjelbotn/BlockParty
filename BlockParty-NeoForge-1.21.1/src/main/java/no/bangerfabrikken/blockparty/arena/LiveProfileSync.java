package no.bangerfabrikken.blockparty.arena;

import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.lang.reflect.Method;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Publishes online players to BlockParty Live and flushes vanilla profile data.
 *
 * Configuration (server environment):
 *   BLOCKPARTY_ONLINE_SYNC_TOKEN - bearer token configured as ONLINE_SYNC_TOKEN in Cloudflare
 *   BLOCKPARTY_LIVE_API_URL      - optional, defaults to the production Worker URL
 */
public final class LiveProfileSync {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String DEFAULT_API = "https://blockparty-live-api.rockthatclock.workers.dev";
    private static final long ONLINE_INTERVAL_TICKS = 20L * 30L;
    private static final long PROFILE_SAVE_INTERVAL_TICKS = 20L * 60L;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final AtomicBoolean WARNED_NO_TOKEN = new AtomicBoolean(false);
    private static long ticks;

    private LiveProfileSync() {}

    public static void playerLogin(ServerPlayer player) {
        postPresenceEvent("login", player);
    }

    public static void playerLogout(ServerPlayer player) {
        postPresenceEvent("logout", player);
    }

    private static void postPresenceEvent(String event, ServerPlayer player) {
        String token = System.getenv("BLOCKPARTY_ONLINE_SYNC_TOKEN");
        if (token == null || token.isBlank()) return;
        String endpoint = DEFAULT_API + "/internal/presence-event";
        String body = "{\"event\":\"" + event + "\",\"uuid\":\"" + player.getUUID()
                + "\",\"name\":\"" + escapeJson(player.getGameProfile().getName()) + "\"}";
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(8))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenAccept(response -> {
                        if (response.statusCode() < 200 || response.statusCode() >= 300) {
                            LOGGER.warn("BlockParty last-seen event returned HTTP {}: {}",
                                    response.statusCode(), response.body());
                        }
                    })
                    .exceptionally(error -> {
                        LOGGER.warn("Could not publish player {} event: {}", event, error.toString());
                        return null;
                    });
        } catch (Exception exception) {
            LOGGER.warn("Could not create player presence event request", exception);
        }
    }


    public static void tick(MinecraftServer server) {
        ticks++;
        if (ticks % PROFILE_SAVE_INTERVAL_TICKS == 0) {
            saveVanillaProfiles(server);
        }
        if (ticks % ONLINE_INTERVAL_TICKS == 0) {
            publishOnlinePlayers(server);
        }
    }

    public static void shutdown(MinecraftServer server) {
        saveVanillaProfiles(server);
        publishEmptyPlayerList();
    }

    private static void saveVanillaProfiles(MinecraftServer server) {
        int savedStats = 0;
        int savedAdvancements = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            try {
                Object stats = invokeNoArg(player, "getStats");
                if (stats != null && invokeSave(stats)) savedStats++;
            } catch (Exception exception) {
                LOGGER.warn("Could not save vanilla stats for {}", player.getGameProfile().getName(), exception);
            }

            try {
                Object advancements = invokePlayerAdvancements(server, player);
                if (advancements != null && invokeSave(advancements)) savedAdvancements++;
            } catch (Exception exception) {
                LOGGER.warn("Could not save advancements for {}", player.getGameProfile().getName(), exception);
            }
        }
        LOGGER.debug("Flushed vanilla profile data for {} player(s): {} stats, {} advancements",
                server.getPlayerList().getPlayerCount(), savedStats, savedAdvancements);
    }

    private static Object invokeNoArg(Object target, String methodName) throws Exception {
        Method method = target.getClass().getMethod(methodName);
        return method.invoke(target);
    }

    private static Object invokePlayerAdvancements(MinecraftServer server, ServerPlayer player) throws Exception {
        Object playerList = server.getPlayerList();
        for (Method method : playerList.getClass().getMethods()) {
            if (!method.getName().equals("getPlayerAdvancements") || method.getParameterCount() != 1) continue;
            if (method.getParameterTypes()[0].isAssignableFrom(player.getClass())) {
                return method.invoke(playerList, player);
            }
        }
        throw new NoSuchMethodException("PlayerList.getPlayerAdvancements(ServerPlayer)");
    }

    private static boolean invokeSave(Object target) throws Exception {
        Method save = target.getClass().getMethod("save");
        save.invoke(target);
        return true;
    }

    private static void publishOnlinePlayers(MinecraftServer server) {
        List<ServerPlayer> online = server.getPlayerList().getPlayers();
        StringBuilder json = new StringBuilder("{\"players\":[");
        for (int i = 0; i < online.size(); i++) {
            ServerPlayer player = online.get(i);
            if (i > 0) json.append(',');
            json.append("{\"uuid\":\"").append(player.getUUID())
                    .append("\",\"name\":\"").append(escapeJson(player.getGameProfile().getName()))
                    .append("\"}");
        }
        json.append("]}");
        postOnline(json.toString());
    }

    private static void publishEmptyPlayerList() {
        postOnline("{\"players\":[]}");
    }

    private static void postOnline(String body) {
        String token = System.getenv("BLOCKPARTY_ONLINE_SYNC_TOKEN");
        if (token == null || token.isBlank()) {
            if (WARNED_NO_TOKEN.compareAndSet(false, true)) {
                LOGGER.warn("Online status sync is disabled: set BLOCKPARTY_ONLINE_SYNC_TOKEN in the Minecraft server environment.");
            }
            return;
        }

        String base = System.getenv("BLOCKPARTY_LIVE_API_URL");
        if (base == null || base.isBlank()) base = DEFAULT_API;
        String endpoint = base.replaceAll("/+$", "") + "/internal/online";

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                    .thenAccept(response -> {
                        if (response.statusCode() < 200 || response.statusCode() >= 300) {
                            LOGGER.warn("BlockParty Live online sync returned HTTP {}: {}",
                                    response.statusCode(), response.body());
                        } else {
                            LOGGER.debug("BlockParty Live online player list updated.");
                        }
                    })
                    .exceptionally(error -> {
                        LOGGER.warn("Could not publish BlockParty online player list: {}", error.toString());
                        return null;
                    });
        } catch (Exception exception) {
            LOGGER.warn("Could not create BlockParty online sync request", exception);
        }
    }

    private static String escapeJson(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '\\' -> escaped.append("\\\\");
                case '"' -> escaped.append("\\\"");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (ch < 0x20) escaped.append(String.format("\\u%04x", (int) ch));
                    else escaped.append(ch);
                }
            }
        }
        return escaped.toString();
    }
}
