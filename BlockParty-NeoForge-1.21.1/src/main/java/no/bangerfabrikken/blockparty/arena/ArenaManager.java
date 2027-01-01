package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

public final class ArenaManager {
    private static final ArenaManager INSTANCE = new ArenaManager();
    private static final String FILE_NAME = "blockparty-arenas.properties";

    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private int lobbyItemRefreshTicks;
    private final Map<UUID, String> enforcedSidebarStates = new HashMap<>();
    /** Forces per-player visibility refresh when the globally tracked objective changes. */
    private String lastTrackedSidebarObjective = "";

    private ArenaManager() {
    }

    public static ArenaManager get() {
        return INSTANCE;
    }

    public Arena get(String id) {
        return arenas.get(normalize(id));
    }

    public Collection<Arena> getAll() {
        return new ArrayList<>(arenas.values());
    }

    public Arena create(String id, ServerPlayer creator) {
        String normalized = normalize(id);
        if (normalized.equals("xmas")) {
            throw new IllegalArgumentException("Denne arena-ID-en er ikke lenger tilgjengelig.");
        }
        if (!normalized.matches("[a-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("Arena-ID må inneholde 1–32 tegn: a-z, 0-9, _ eller -.");
        }
        if (arenas.containsKey(normalized)) {
            throw new IllegalArgumentException("En arena med dette navnet finnes allerede.");
        }
        // Registration must be metadata-only. Do not treat the creator's current
        // position as the lobby: setLobby() immediately renders the default lobby
        // displays, and the lobby tick paints its dance floor around that position.
        // The builder configures the real spawn later with /bp setlobby <id>.
        Arena arena = new Arena(normalized, creator.serverLevel());
        arenas.put(normalized, arena);
        return arena;
    }

    public boolean remove(String id) {
        Arena arena = get(id);
        if (arena == null) return false;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            throw new IllegalStateException("Arenaen har spillere eller kjører et spill. Stopp den og tøm den først.");
        }
        arenas.remove(normalize(id));
        return true;
    }

    public Arena findArena(UUID playerId) {
        for (Arena arena : arenas.values()) {
            if (arenaHasPlayer(arena, playerId)) return arena;
        }
        return null;
    }

    /** Recovery lookup used only by /bp leave when a player's session bookkeeping is stale. */
    public Arena findArenaForLeave(ServerPlayer player) {
        Arena registered = findArena(player.getUUID());
        if (registered != null) return registered;
        Arena nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Arena arena : arenas.values()) {
            if (!arena.canLocatePlayerForLeave(player)) continue;
            double dx = arena.getPos1().getX() - player.getX();
            double dz = arena.getPos1().getZ() - player.getZ();
            double distance = dx * dx + dz * dz;
            if (distance < nearestDistance) {
                nearest = arena;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    /** Returns the first configured arena for the simple /bp lobby shortcut. */
    public Arena findDefaultLobbyArena() {
        for (Arena arena : arenas.values()) if (arena.isConfigured()) return arena;
        return null;
    }

    /** Find the closest open lobby near a player, even before they have joined the match. */
    public Arena findLobbyArenaFor(ServerPlayer player) {
        Arena closest = null;
        double bestDistance = Double.MAX_VALUE;
        for (Arena arena : arenas.values()) {
            if (!arena.isLobbyAccessibleTo(player)) continue;
            double dx = arena.getLobbyX() - player.getX();
            double dy = arena.getLobbyY() - player.getY();
            double dz = arena.getLobbyZ() - player.getZ();
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance < bestDistance) {
                closest = arena;
                bestDistance = distance;
            }
        }
        return closest;
    }

    private boolean arenaHasPlayer(Arena arena, UUID playerId) {
        // A return location is also an active BlockParty session, even if a previous
        // phase transition temporarily removed the UUID from the live-player set.
        return arena.containsPlayer(playerId) || arena.hasReturnLocation(playerId);
    }

    public void tick(MinecraftServer server) {
        // Keep joined lobby inventories locked every server tick. Visual upgrades are
        // still refreshed once per second; inventory enforcement only syncs on changes.
        boolean refreshLobbyVisuals = ++lobbyItemRefreshTicks >= 20;
        if (refreshLobbyVisuals) lobbyItemRefreshTicks = 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Arena lobbyArena = findLobbyArenaFor(player);
            if (lobbyArena != null && lobbyArena.hasReturnLocation(player.getUUID())) {
                if (refreshLobbyVisuals) lobbyArena.applyVisualUpgrade();
                lobbyArena.ensureLobbyItems(player);
            }
        }
        for (Arena arena : arenas.values()) {
            arena.tick(server);
        }
        enforceSidebarVisibility(server);
    }

    /**
     * Owns the final per-player sidebar decision. This also clears a legacy global
     * bp_match sidebar persisted by older BlockParty builds in scoreboard.dat.
     */
    private void enforceSidebarVisibility(MinecraftServer server) {
        // Keep the active match objective registered with ServerScoreboard so its
        // objective and score updates are tracked and sent to clients. A raw
        // ClientboundSetDisplayObjectivePacket alone does not start that tracking.
        var globalSidebar = server.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        String trackedName = globalSidebar == null ? "" : globalSidebar.getName();
        boolean globalObjectiveChanged = !trackedName.equals(lastTrackedSidebarObjective);
        lastTrackedSidebarObjective = trackedName;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Arena matchArena = null;
            Arena lobbyArena = null;
            boolean suppressSidebar = false;
            for (Arena arena : arenas.values()) {
                if (arena.shouldSuppressSidebarFor(player)) {
                    suppressSidebar = true;
                    continue;
                }
                if (matchArena == null && arena.shouldShowMatchSidebarTo(player)) {
                    matchArena = arena;
                }
                if (lobbyArena == null && arena.hasLobbyStatsSidebarFor(player.getUUID())) {
                    lobbyArena = arena;
                }
            }

            String desiredState = suppressSidebar ? "suppressed"
                    : matchArena != null ? "match:" + matchArena.getId()
                    : lobbyArena != null ? "lobby:" + lobbyArena.getId() : "none";
            String previousState = enforcedSidebarStates.put(player.getUUID(), desiredState);

            // Re-apply visibility when a player's arena state changes or when
            // the tracked global objective changes. This hides the match sidebar
            // from spectators/non-participants while keeping it visible to players.
            if (globalObjectiveChanged || !desiredState.equals(previousState)) {
                if (suppressSidebar) {
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket(
                            DisplaySlot.SIDEBAR, null));
                } else if (matchArena != null) {
                    matchArena.sendMatchSidebarTo(player);
                } else if (lobbyArena != null) {
                    lobbyArena.sendLobbyStatsSidebarTo(player);
                } else {
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket(
                            DisplaySlot.SIDEBAR, null));
                }
            } else if (matchArena != null) {
                // Teleport and respawn can reset the client display slot mid-match.
                matchArena.sendMatchSidebarTo(player);
            }
        }
    }

    /** True when a player is physically inside any BlockParty lobby, arena or spectator footprint. */
    public boolean isInsideAnyProtectedArea(ServerPlayer player) {
        if (player == null) return false;
        for (Arena arena : arenas.values()) {
            if (arena.protectsLocation(player.serverLevel(), player.getX(), player.getY(), player.getZ())) return true;
        }
        return false;
    }

    /** Allow and count only valid snow-floor breaks made by active Spleef players. */
    public boolean handleSpleefBlockBreak(ServerPlayer player, net.minecraft.core.BlockPos pos,
                                          net.minecraft.world.level.block.state.BlockState state) {
        for (Arena arena : arenas.values()) {
            if (arena.handleSpleefBlockBreak(player, pos, state)) return true;
        }
        return false;
    }

    /** Whether a location belongs to any configured BlockParty arena/lobby footprint. */
    public boolean isProtectedMobLocation(ServerLevel level, double x, double y, double z) {
        for (Arena arena : arenas.values()) {
            if (arena.protectsLocation(level, x, y, z)) return true;
        }
        return false;
    }

    /** Cancel vanilla fall damage while a BlockParty jump power-up is active. */
    public boolean handleFallDamage(ServerPlayer player) {
        // No fall damage anywhere inside an accessible BlockParty lobby, even for
        // visitors who have not registered for the next match yet.
        for (Arena lobby : arenas.values()) {
            if (lobby.isInsideLobbyArea(player)) return true;
        }
        Arena arena = findArena(player.getUUID());
        if (arena == null || !arena.shouldCancelFallDamage(player)) return false;
        arena.consumeLeapFallProtection(player);
        return true;
    }

    /** Cancels fall/void deaths for active players once they cross the arena elimination line. */
    public boolean handleOutOfBoundsDeath(ServerPlayer player) {
        // Handle death before the normal tick-based bounds elimination can run.
        Arena arena = findArena(player.getUUID());
        return arena != null && arena.handleOutOfBoundsDeath(player);
    }

    public void refreshLobbyDisplays() {
        for (Arena arena : arenas.values()) arena.refreshLobbyDisplays();
    }

    public void handleLogout(ServerPlayer player) {
        enforcedSidebarStates.remove(player.getUUID());
        Arena arena = findArena(player.getUUID());
        if (arena != null) arena.handleLogout(player);
    }

    public boolean handleBeaconInteraction(ServerPlayer player, BlockPos pos) {
        Arena arena = findArena(player.getUUID());
        return arena != null && arena.handleBeaconInteraction(player, pos);
    }

    /** Blocks right-click reveal attempts against a player's fake Cotton Picker floor view. */
    public boolean handleCottonPickerBlockInteraction(ServerPlayer player, BlockPos pos) {
        Arena arena = player == null ? null : findArena(player.getUUID());
        return arena != null && arena.handleCottonPickerBlockInteraction(player, pos);
    }

    public void load(MinecraftServer server) {
        arenas.clear();
        Path file = getFile(server);
        if (!Files.exists(file)) {
            BlockPartyMod.LOGGER.info("No saved BlockParty arenas found yet.");
            return;
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(file)) {
            properties.load(input);
        } catch (IOException exception) {
            BlockPartyMod.LOGGER.error("Could not load BlockParty arena file {}", file, exception);
            return;
        }

        String ids = properties.getProperty("arena.ids", "");
        for (String rawId : ids.split(",")) {
            String id = normalize(rawId.trim());
            if (id.isBlank()) continue;
            // Keep legacy world configuration safe while retiring the seasonal map.
            if (id.equals("xmas")) {
                BlockPartyMod.LOGGER.info("Ignoring a retired seasonal arena registration.");
                continue;
            }
            // Festival was an experimental second layout and is no longer supported.
            // Skip its saved registration; the configured BlockParty arena remains untouched.
            if (id.equals("festival")) {
                BlockPartyMod.LOGGER.info("Skipping retired Festival arena registration.");
                continue;
            }
            try {
                String prefix = "arena." + id + ".";
                String dimensionText = properties.getProperty(prefix + "dimension");
                if (dimensionText == null) continue;
                ResourceLocation dimensionId = ResourceLocation.parse(dimensionText);
                ResourceKey<Level> dimensionKey = ResourceKey.create(Registries.DIMENSION, dimensionId);
                ServerLevel level = server.getLevel(dimensionKey);
                if (level == null) {
                    BlockPartyMod.LOGGER.warn("Skipping BlockParty arena '{}': dimension {} is not available.", id, dimensionText);
                    continue;
                }

                Arena arena = new Arena(id, level);
                arena.setManuallyConfigured(Boolean.parseBoolean(properties.getProperty(prefix + "manualSetup", "false")));
                String first = properties.getProperty(prefix + "pos1", "");
                String second = properties.getProperty(prefix + "pos2", "");
                if (!first.isBlank() && !second.isBlank()) {
                    arena.setLoadedCorners(parseBlockPos(first), parseBlockPos(second));
                }
                String regionFirst = properties.getProperty(prefix + "regionPos1", "");
                String regionSecond = properties.getProperty(prefix + "regionPos2", "");
                if (!regionFirst.isBlank() && !regionSecond.isBlank()) {
                    arena.setLoadedRegionCorners(parseBlockPos(regionFirst), parseBlockPos(regionSecond));
                }
                String ringFirst = properties.getProperty(prefix + "colorRingPos1", "");
                String ringSecond = properties.getProperty(prefix + "colorRingPos2", "");
                if (!ringFirst.isBlank() && !ringSecond.isBlank()) {
                    arena.setLoadedColorRingCorners(parseBlockPos(ringFirst), parseBlockPos(ringSecond));
                }
                String spectator = properties.getProperty(prefix + "spectator", "");
                if (!spectator.isBlank()) {
                    float spectatorYaw = Float.parseFloat(properties.getProperty(prefix + "spectatorYaw", "0"));
                    arena.setLoadedSpectatorSpawn(parseBlockPos(spectator), spectatorYaw);
                }
                String podium = properties.getProperty(prefix + "podium", "");
                if (!podium.isBlank()) arena.setLoadedPodiumCenter(parseBlockPos(podium));
                String leaderboard = properties.getProperty(prefix + "leaderboard", "");
                if (!leaderboard.isBlank()) {
                    float leaderboardYaw = Float.parseFloat(properties.getProperty(prefix + "leaderboardYaw", "90"));
                    arena.setLoadedLeaderboard(parseBlockPos(leaderboard), leaderboardYaw);
                }
                String display = properties.getProperty(prefix + "display", "");
                if (!display.isBlank()) {
                    float displayYaw = Float.parseFloat(properties.getProperty(prefix + "displayYaw", "0"));
                    arena.setLoadedTargetDisplay(parseBlockPos(display), displayYaw);
                }
                String lobbyScreen = properties.getProperty(prefix + "lobbyScreen", "");
                if (!lobbyScreen.isBlank()) {
                    float screenYaw = Float.parseFloat(properties.getProperty(prefix + "lobbyScreenYaw", "180"));
                    arena.setLoadedLobbyScreen(parseBlockPos(lobbyScreen), screenYaw);
                }
                String lobby = properties.getProperty(prefix + "lobby", "");
                if (!lobby.isBlank()) {
                    String[] parts = lobby.split(",");
                    if (parts.length == 5) {
                        arena.setLobby(level,
                                Double.parseDouble(parts[0]),
                                Double.parseDouble(parts[1]),
                                Double.parseDouble(parts[2]),
                                Float.parseFloat(parts[3]),
                                Float.parseFloat(parts[4]));
                    }
                }
                arenas.put(id, arena);
            } catch (Exception exception) {
                BlockPartyMod.LOGGER.warn("Skipping invalid saved BlockParty arena '{}'.", id, exception);
            }
        }
        BlockPartyMod.LOGGER.info("Loaded {} BlockParty arena(s).", arenas.size());
    }

    public void save(MinecraftServer server) {
        Properties properties = new Properties();
        StringBuilder ids = new StringBuilder();
        for (Arena arena : arenas.values()) {
            if (!arena.hasLobby()) continue;
            if (ids.length() > 0) ids.append(',');
            ids.append(arena.getId());
            String prefix = "arena." + arena.getId() + ".";
            properties.setProperty(prefix + "dimension", arena.getDimensionId());
            if (arena.isManuallyConfigured()) properties.setProperty(prefix + "manualSetup", "true");
            if (arena.getPos1() != null) properties.setProperty(prefix + "pos1", serialize(arena.getPos1()));
            if (arena.getPos2() != null) properties.setProperty(prefix + "pos2", serialize(arena.getPos2()));
            if (arena.getRegionPos1() != null) properties.setProperty(prefix + "regionPos1", serialize(arena.getRegionPos1()));
            if (arena.getRegionPos2() != null) properties.setProperty(prefix + "regionPos2", serialize(arena.getRegionPos2()));
            if (arena.getColorRingPos1() != null) properties.setProperty(prefix + "colorRingPos1", serialize(arena.getColorRingPos1()));
            if (arena.getColorRingPos2() != null) properties.setProperty(prefix + "colorRingPos2", serialize(arena.getColorRingPos2()));
            if (arena.getSpectatorSpawn() != null) {
                properties.setProperty(prefix + "spectator", serialize(arena.getSpectatorSpawn()));
                properties.setProperty(prefix + "spectatorYaw", Float.toString(arena.getSpectatorSpawnYaw()));
            }
            if (arena.getPodiumCenter() != null) {
                properties.setProperty(prefix + "podium", serialize(arena.getPodiumCenter()));
            }
            if (arena.getLeaderboardCenter() != null) {
                properties.setProperty(prefix + "leaderboard", serialize(arena.getLeaderboardCenter()));
                properties.setProperty(prefix + "leaderboardYaw", Float.toString(arena.getLeaderboardYaw()));
            }
            if (arena.getDisplayCenter() != null) {
                properties.setProperty(prefix + "display", serialize(arena.getDisplayCenter()));
                properties.setProperty(prefix + "displayYaw", Float.toString(arena.getTargetDisplayYaw()));
            }
            if (arena.getLobbyScreenCenter() != null) {
                properties.setProperty(prefix + "lobbyScreen", serialize(arena.getLobbyScreenCenter()));
                properties.setProperty(prefix + "lobbyScreenYaw", Float.toString(arena.getLobbyScreenYaw()));
            }
            properties.setProperty(prefix + "lobby", String.join(",",
                    Double.toString(arena.getLobbyX()),
                    Double.toString(arena.getLobbyY()),
                    Double.toString(arena.getLobbyZ()),
                    Float.toString(arena.getLobbyYaw()),
                    Float.toString(arena.getLobbyPitch())));
        }
        properties.setProperty("arena.ids", ids.toString());

        Path file = getFile(server);
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream output = Files.newOutputStream(file)) {
                properties.store(output, "BlockParty arena configuration - generated automatically");
            }
        } catch (IOException exception) {
            BlockPartyMod.LOGGER.error("Could not save BlockParty arenas to {}", file, exception);
        }
    }

    public void shutdown(MinecraftServer server) {
        for (Arena arena : arenas.values()) {
            if (arena.isRunning()) arena.stop(server);
        }
    }

    private static Path getFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME);
    }

    private static String normalize(String id) {
        return id.toLowerCase(java.util.Locale.ROOT);
    }

    private static String serialize(BlockPos pos) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    private static BlockPos parseBlockPos(String value) {
        String[] parts = value.split(",");
        if (parts.length != 3) throw new IllegalArgumentException("Expected x,y,z");
        return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }
}
