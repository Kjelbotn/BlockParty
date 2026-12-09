package no.bangerfabrikken.blockparty.arena;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.neoforged.neoforge.network.PacketDistributor;
import no.bangerfabrikken.blockparty.network.MusicControlPayload;
import no.bangerfabrikken.blockparty.network.PowerUpVisualPayload;
import no.bangerfabrikken.blockparty.network.BlockPartyHudPayload;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.Items;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.joml.Vector3f;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.util.BlockPartyColors;
import no.bangerfabrikken.blockparty.util.BlockPartyText;
import no.bangerfabrikken.blockparty.podium.Podium2Manager;
import no.bangerfabrikken.blockparty.sound.ModSounds;
import no.bangerfabrikken.blockparty.arena.MusicTrackManager.Track;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class Arena {
    public enum Phase {
        WAITING, COUNTDOWN, TELEPORT_COUNTDOWN, PREPARE, FALL, WAITING_FOR_COLOR, MEMORY_REVEAL, MEMORY_FIND, FINISHING
    }

    public enum GameMode { CLASSIC, MEMORY, HARDCORE }

    private enum RoundEvent { NONE, COLOR_CHAOS, BLACKOUT, RAINBOW_RUSH, SLIPPERY_FLOOR, INVISIBLE_COLORS, COLOR_HUNT, BLIZZARD, COLOR_INFECTION, TNT_RAIN }

    private enum PowerUp {
        SPEED_UPGRADE, NIGHT_VISION, SUPER_JUMP, SLOWNESS, LEAP, COLOR_TELEPORTER, COLOR_SCANNER,
        LUCKY_LANDING, COLOR_RAIN, COTTON_PICKER, BLACKOUT, FAKE_COLOR, PUMPKIN_VISION, PANIC_MODE, FULL_SOM_FAEN, FREEZE, TNT
    }

    private static final ResourceLocation XMAS_AMBIENT_SOUND = ResourceLocation.fromNamespaceAndPath("blockparty_music", "ambient_christmas");

    private static final List<String> ELIMINATION_MESSAGES = List.of(
            "ELIMINERT!",
            "DÆVVA!",
            "GJEKK PÅ EIN SMELL!",
            "GREIDE IKKE MER!",
            "BURDE GÅTT TIL SPECSAVERS!",
            "GG!",
            "RIP!",
            "NOOB!",
            "BEDRE LYKKE NESTE GANG!",
            "TAKK FOR DEG!",
            "HMS KOMMER Å TAR DEG!",
            "BANGERFABRIKKEN DOES NOT APPROVE!"
    );

    public static final int MAX_ROUNDS = 25;
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 10;
    private static final int MAX_FLOOR_BLOCKS = 50 * 50;
    private static final int START_COUNTDOWN_TICKS = 200; // 10 seconds in lobby
    private static final int TELEPORT_COUNTDOWN_TICKS = 100; // 5 seconds after teleport
    private static final long TELEPORT_SUNSET_END = 13_500L;
    // These transition phases pause the music, so they are deliberately not
    // included in the song-time budget. They remain fixed gameplay transitions.
    private static final int FALL_TICKS = 35;
    private static final int WAITING_FOR_COLOR_TICKS = 20; // One-second floor reveal between rounds
    private static final int MEMORY_REVEAL_TICKS = 100; // Starts at 5 seconds; shortens as the match progresses
    private static final int MEMORY_FIND_START_TICKS = 160; // First round: 8 seconds to find the colour before the floor falls

    private int getMemoryRevealDurationTicks(int roundNumber) {
        return Math.max(40, MEMORY_REVEAL_TICKS - Math.max(0, roundNumber - 1) * 2);
    }

    private int getMemoryFindDurationTicks(int roundNumber) {
        // Keep each duration for two rounds, then subtract half a second.
        int reductions = Math.max(0, roundNumber - 1) / 2;
        return Math.max(40, MEMORY_FIND_START_TICKS - reductions * 10);
    }
    // Fixed 25-round countdown schedule. Six seconds is the hard maximum.
    private static final int[] ROUND_DURATIONS_TICKS = {
            120, 110, 110, 100, 100, 90, 90, 80, 80, 70,
            70, 60, 60, 50, 50, 40, 40, 30, 30, 20,
            20, 10, 10, 10, 10
    };

    public static int getTrackRoundLimit(Track track) {
        return MAX_ROUNDS;
    }

    private int getMatchRoundLimit() {
        return MAX_ROUNDS;
    }

    private int getRoundDurationTicks(int roundNumber) {
        int index = Math.max(0, Math.min(roundNumber - 1, ROUND_DURATIONS_TICKS.length - 1));
        return ROUND_DURATIONS_TICKS[index];
    }

    private int getFallDurationTicks() {
        return FALL_TICKS;
    }

    private static final int TARGET_BLOCK_SLOT = 4; // middle hotbar slot (1-based slot 5)
    private static final int COLOR_CHAOS_LEFT_SLOT = 3; // hotbar slot 4
    private static final int COLOR_CHAOS_RIGHT_SLOT = 5; // hotbar slot 6


    private final String id;
    private ServerLevel level;
    private BlockPos pos1;
    private BlockPos pos2;
    /** Optional outer cuboid covering the complete custom arena and lobby. */
    private BlockPos regionPos1;
    private BlockPos regionPos2;
    /** Optional cuboid enclosing only the white concrete colour-indicator ring. */
    private BlockPos colorRingPos1;
    private BlockPos colorRingPos2;
    private BlockPos displayCenter;
    private BlockPos leaderboardCenter;
    /** Optional custom feet position for the winner podium; the block below is its floor. */
    private BlockPos podiumCenter;
    private float leaderboardYaw = 90.0F;
    /** Optional custom feet position for eliminated players' spectator spawn. */
    private BlockPos spectatorSpawn;
    private float spectatorSpawnYaw;
    private boolean customDisplayPosition;
    private float targetDisplayYaw;
    private String lastXmasScreenText;
    private String lastXmasDjScreenSignature;
    private boolean xmasHeadingUpdated;
    private BlockPos lobbyScreenCenter;
    private float lobbyScreenYaw = 180.0F;
    private double lobbyX;
    private double lobbyY;
    private double lobbyZ;
    private float lobbyYaw;
    private float lobbyPitch;
    private boolean lobbySet;
    private boolean manuallyConfigured;
    private boolean visualUpgradeApplied;
    private long teleportSunsetStartTime = Long.MIN_VALUE;
    private long teleportSunsetEndTime = Long.MIN_VALUE;

    private final Set<UUID> players = new LinkedHashSet<>();
    /** Per-player preference for the next match; Classic is the default. */
    private final Map<UUID, GameMode> preferredGameModes = new HashMap<>();
    private final Set<UUID> alive = new LinkedHashSet<>();
    /** Players eliminated from the current match, retained in Adventure mode in the spectator area. */
    private final Set<UUID> eliminatedPlayers = new LinkedHashSet<>();
    private final Set<UUID> pendingEliminations = new LinkedHashSet<>();
    private final Map<UUID, GameType> originalGameModes = new HashMap<>();
    private final Map<UUID, InventorySnapshot> originalHeldItems = new HashMap<>();
    private final Map<UUID, FoodSnapshot> originalFoodStates = new HashMap<>();
    private final Map<UUID, ReturnLocation> returnLocations = new HashMap<>();
    private record ReturnLocation(ServerLevel level, double x, double y, double z, float yaw, float pitch) { }
    private final Map<UUID, Set<Holder<MobEffect>>> roundPowerupEffects = new HashMap<>();
    /** SPEED UPGRADE and SUPER JUMP expire after the end of the following round. */
    private final Map<UUID, Map<Holder<MobEffect>, Integer>> extendedPowerupExpiryRounds = new HashMap<>();
    /** Fake hotbar colours are local to one player and never alter the authoritative target. */
    private final Map<UUID, DyeColor> fakeDisplayedColors = new HashMap<>();
    private final Set<UUID> pumpkinVisionPlayers = new HashSet<>();
    private final Map<UUID, Long> pumpkinVisionExpiryTicks = new HashMap<>();
    private final Set<UUID> panicModePlayers = new HashSet<>();
    private final Map<UUID, Integer> points = new HashMap<>();
    /** Progression points earned during this match; unlike points, this includes milestone rewards. */
    private final Map<UUID, Integer> matchProgressionPoints = new HashMap<>();
    private final Map<UUID, Integer> powerupsCollected = new HashMap<>();
    private final Map<UUID, Integer> matchStartPersonalBest = new HashMap<>();
    private final Set<UUID> personalBestNotified = new HashSet<>();
    private final Set<UUID> leapFallProtection = new HashSet<>();
    private final Set<UUID> luckyLanding = new HashSet<>();
    private record FreezeState(double x, double y, double z, float yaw, float pitch, int ticksLeft) {
        FreezeState tick() { return new FreezeState(x, y, z, yaw, pitch, ticksLeft - 1); }
    }
    private final Map<UUID, FreezeState> frozenPlayers = new HashMap<>();
    /** Players currently seeing the floor as white wool; this is client-only and lasts one round. */
    private final Set<UUID> cottonPickerPlayers = new HashSet<>();
    /** Independent three-second scanner effect for each player who collects it. */
    private final Map<UUID, Integer> scannerTicks = new HashMap<>();
    private long matchStartTick;
    private long lastMatchDurationTicks;
    // Last tick a player was physically standing on the announced target tile.
    // This small grace window prevents a block-removal/tick-order race at round end.
    private final Map<UUID, Long> lastTargetContactTick = new HashMap<>();
    private final Map<UUID, BlockPos> lastTargetContactPos = new HashMap<>();
    private final Map<BlockPos, BlockState> originalFloorSnapshot = new HashMap<>();
    private final Map<BlockPos, BlockState> originalArenaAccentSnapshot = new HashMap<>();
    private final List<BlockPos> musicLightPositions = new ArrayList<>();
    private final Map<BlockPos, BlockState> floorSnapshot = new HashMap<>();
    private final Set<DyeColor> palette = EnumSet.noneOf(DyeColor.class);
    private final Random random = new Random();

    private Phase phase = Phase.WAITING;
    private GameMode gameMode = GameMode.CLASSIC;
    private int timerTicks;
    private int round;
    private DyeColor targetColor;
    private DyeColor previousTargetColor;

    private DyeColor secondaryTargetColor;
    private RoundEvent activeRoundEvent = RoundEvent.NONE;
    private RoundEvent lastRoundEvent = RoundEvent.NONE;
    private int nextEventRound = 3;
    private int roundEventElapsedTicks;
    private int rainbowSwitchesRemaining;
    private int rainbowSwitchDelayTicks;
    private final List<DyeColor> rainbowRushColors = new ArrayList<>();
    private boolean invisibleColorsHidden;
    private int blizzardRoundsRemaining;
    /** Wind direction stays fixed throughout each gust, then changes after a brief lull. */
    private Vec3 blizzardWindDirection = Vec3.ZERO;
    private int blizzardWindCycle = -1;
    private final Set<BlockPos> infectedFloorBlocks = new HashSet<>();
    private final Map<BlockPos, Integer> pendingTntRainBombs = new HashMap<>();
    private final Map<UUID, Vec3> slipperyMomentum = new HashMap<>();
    private final List<DyeColor> colorHuntColors = new ArrayList<>();
    private boolean colorHuntClueHidden;
    private int previousPattern = -1;
    private final List<Integer> recentPatterns = new ArrayList<>();
    private boolean soloMode;
    /** True while running a no-player rehearsal controlled from the lobby. */
    private boolean debugMode;
    private UUID debugBotId;
    private UUID lastEliminatedPlayer;
    private UUID matchWinnerId;
    private final List<String> lastPodium = new ArrayList<>();
    /** Player UUIDs in podium order: first (gold), second (iron), third (copper). */
    private final List<UUID> lastPodiumPlayers = new ArrayList<>();
    private final Map<UUID, Integer> podiumFreezeTicks = new HashMap<>();
    private final Map<UUID, BlockPos> podiumFreezePositions = new HashMap<>();
    /** Original lobby floor blocks temporarily replaced by winner podium columns. */
    private final Map<BlockPos, BlockState> podiumFloorSnapshot = new HashMap<>();
    /** Ticks remaining before the post-match podium and its holograms are removed. */
    private int podiumDisplayTicks;
    /** Repeated colourful bursts around podium finishers for the five-second presentation. */
    private int podiumFireworksTicks;
    private int lastDancePattern = -1;

    /** Active beacon blocks are placed one block above five separate floor tiles. */
    private final Map<BlockPos, BlockState> activeBeacons = new HashMap<>();
    static final String RANDOM_MUSIC_VOTE = "__random__";
    private final Map<UUID, String> musicVotes = new HashMap<>();
    /** Number of distinct song selections per player: initial vote plus at most two changes. */
    private final Map<UUID, Integer> musicVoteChanges = new HashMap<>();
    private final Set<UUID> musicVotingUnlocked = new HashSet<>();
    private final Set<UUID> fullLobbyInventoryNotices = new HashSet<>();
    private String selectedMusicTrackId;
    private boolean selectedMusicWasRandom;
    private Objective sidebarObjective;
    private Objective previousSidebarObjective;
    private static final Map<UUID, Objective> lobbyStatsObjectives = new HashMap<>();
    private static final Set<UUID> lobbyStatsObjectivesKnownByClient = new HashSet<>();
    private static final Set<UUID> ACTIVE_LOBBY_STATS_VIEWERS = new HashSet<>();
    private int scoreboardTick;
    private int djBeatTicks;
    private int djPulseTicks;
    private int musicTicksRemaining;
    /** One-time lead-in for Dåseduft i luften: the song's spoken count-in aligns with 3-2-1. */
    private int musicStartDelayTicks;
    /** Absolute shared start instant for preloaded music; keeps song time at zero during preparation. */
    private long musicScheduledStartAtEpochMillis;
    private int daseduftCountdownElapsedTicks;
    private boolean musicFinished;
    private boolean musicPaused;
    private int lastPowerupRound = -10;
    /** Seven-second INNI/HODET/DITT screen cycle for the BareTruls track. */
    private int specialScreenTicks;
    /** COLOR RAIN collected in one round is applied only to the next generated floor. */
    private int colorRainCharges;
    /** New floor colors waiting for their physical snowballs to be released. */
    private final List<Map.Entry<BlockPos, BlockState>> pendingColorRainBlocks = new ArrayList<>();
    private ResourceLocation activeMusicId;
    private long originalDayTime = Long.MIN_VALUE;
    private Boolean originalDaylightCycle;
    private Boolean originalWeatherCycle;

    public Arena(String id, ServerLevel level) {
        this.id = id;
        this.level = level;
    }

    public void setManuallyConfigured(boolean value) { this.manuallyConfigured = value; }
    public boolean isManuallyConfigured() { return manuallyConfigured; }

    public String getId() { return id; }
    public ServerLevel getLevel() { return level; }
    public BlockPos getPos1() { return pos1; }
    public BlockPos getPos2() { return pos2; }
    public BlockPos getRegionPos1() { return regionPos1; }
    public BlockPos getRegionPos2() { return regionPos2; }
    public BlockPos getColorRingPos1() { return colorRingPos1; }
    public BlockPos getColorRingPos2() { return colorRingPos2; }
    public BlockPos getDisplayCenter() { return displayCenter; }
    public BlockPos getLeaderboardCenter() { return leaderboardCenter; }
    public BlockPos getPodiumCenter() { return podiumCenter; }
    public void setLoadedPodiumCenter(BlockPos position) { this.podiumCenter = position == null ? null : position.immutable(); }
    public void setPodiumCenter(BlockPos position) {
        clearWinnerPodiumAtDjBooth();
        this.podiumCenter = position == null ? null : position.immutable();
    }
    public float getLeaderboardYaw() { return leaderboardYaw; }
    public BlockPos getSpectatorSpawn() { return spectatorSpawn; }
    public float getSpectatorSpawnYaw() { return spectatorSpawnYaw; }
    public void setSpectatorSpawn(BlockPos position, float yaw) {
        this.spectatorSpawn = position == null ? null : position.immutable();
        this.spectatorSpawnYaw = yaw;
    }
    public void setLoadedSpectatorSpawn(BlockPos position, float yaw) { setSpectatorSpawn(position, yaw); }
    public void setLeaderboard(BlockPos center, float yaw) {
        this.leaderboardCenter = center == null ? null : center.immutable();
        this.leaderboardYaw = yaw;
        refreshLobbyLeaderboard();
    }
    public void setLoadedLeaderboard(BlockPos center, float yaw) { setLeaderboard(center, yaw); }
    public void setDisplayCenter(BlockPos displayCenter) {
        this.displayCenter = displayCenter == null ? null : displayCenter.immutable();
        this.customDisplayPosition = displayCenter != null;
        this.targetDisplayYaw = 0.0F;
        updateArenaWelcomeDisplay();
        refreshLobbyDisplays();
    }
    public void setTargetDisplay(BlockPos center, float yaw) {
        this.displayCenter = center == null ? null : center.immutable();
        this.targetDisplayYaw = yaw;
        this.customDisplayPosition = center != null;
        updateArenaWelcomeDisplay();
        refreshLobbyDisplays();
    }
    public void setLoadedTargetDisplay(BlockPos center, float yaw) { setTargetDisplay(center, yaw); }
    public float getTargetDisplayYaw() { return targetDisplayYaw; }
    private double getTargetDisplayFrontX() { return -Math.sin(Math.toRadians(targetDisplayYaw)); }
    private double getTargetDisplayFrontZ() { return Math.cos(Math.toRadians(targetDisplayYaw)); }
    public void setLobbyScreen(BlockPos center, float yaw) {
        this.lobbyScreenCenter = center == null ? null : center.immutable();
        this.lobbyScreenYaw = yaw;
        refreshDjScreen();
    }
    public void setLoadedLobbyScreen(BlockPos center, float yaw) { setLobbyScreen(center, yaw); }
    public void clearTargetDisplay() {
        if (level != null && displayCenter != null) {
            AABB area = new AABB(displayCenter.getX() - 64, displayCenter.getY() - 16, displayCenter.getZ() - 12,
                    displayCenter.getX() + 64, displayCenter.getY() + 16, displayCenter.getZ() + 16);
            String tag = "bp_target_" + id;
            for (Display.TextDisplay display : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                    entity -> entity.getTags().contains(tag) || entity.getTags().contains(tag + "_heading"))) display.discard();
        }
        displayCenter = null;
        customDisplayPosition = false;
    }

    public void clearLobbyScreen() {
        if (level != null && lobbySet) {
            double x = lobbyScreenCenter == null ? lobbyX : lobbyScreenCenter.getX();
            double y = lobbyScreenCenter == null ? lobbyY + 9 : lobbyScreenCenter.getY();
            double z = lobbyScreenCenter == null ? lobbyZ + 35 : lobbyScreenCenter.getZ();
            AABB area = new AABB(x - 40, y - 16, z - 40, x + 40, y + 12, z + 40);
            String tag = "bp_dj_" + id;
            for (Display.TextDisplay display : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                    entity -> entity.getTags().contains(tag) || entity.getTags().stream().anyMatch(t -> t.startsWith(tag)))) display.discard();
        }
        lobbyScreenCenter = null;
        manuallyConfigured = true;
        lastXmasDjScreenSignature = null;
    }

    public void clearLeaderboard() {
        if (level != null && lobbySet) {
            double x = leaderboardCenter == null ? lobbyX + 30 : leaderboardCenter.getX();
            double y = leaderboardCenter == null ? lobbyY + 7 : leaderboardCenter.getY();
            double z = leaderboardCenter == null ? lobbyZ + 18 : leaderboardCenter.getZ();
            AABB area = new AABB(x - 40, y - 20, z - 40, x + 40, y + 20, z + 40);
            String tag = "blockparty_lb_" + id;
            for (Display.TextDisplay display : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                    entity -> entity.getTags().contains(tag))) display.discard();
        }
        leaderboardCenter = null;
        manuallyConfigured = true;
    }

    public BlockPos getLobbyScreenCenter() { return lobbyScreenCenter; }
    public float getLobbyScreenYaw() { return lobbyScreenYaw; }
    public Phase getPhase() { return phase; }
    public int getRound() { return round; }
    public boolean isMusicPaused() { return musicPaused; }
    public Track getActiveMusicTrack() {
        return activeMusicId == null || selectedMusicTrackId == null
                ? null : MusicTrackManager.get(id, selectedMusicTrackId);
    }
    public int getPlayerCount() { return players.size(); }
    public boolean containsPlayer(UUID playerId) { return players.contains(playerId); }
    public boolean hasReturnLocation(UUID playerId) { return returnLocations.containsKey(playerId); }

    /** Match sidebar is visible only to enrolled players physically inside this arena during a live match. */
    public boolean shouldShowMatchSidebarTo(ServerPlayer player) {
        return player != null && sidebarObjective != null && isGameInProgress()
                && players.contains(player.getUUID());
    }

    public void sendMatchSidebarTo(ServerPlayer player) {
        if (player != null && sidebarObjective != null) {
            player.connection.send(new ClientboundSetDisplayObjectivePacket(
                    DisplaySlot.SIDEBAR, sidebarObjective));
        }
    }

    public boolean hasLobbyStatsSidebarFor(UUID playerId) {
        return playerId != null && ACTIVE_LOBBY_STATS_VIEWERS.contains(playerId)
                && lobbyStatsObjectives.containsKey(playerId);
    }

    public void sendLobbyStatsSidebarTo(ServerPlayer player) {
        if (player == null) return;
        Objective objective = lobbyStatsObjectives.get(player.getUUID());
        player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective));
    }

    /** Fallback for /bp leave if a session UUID was lost: only match players physically near this running arena. */
    public boolean canLocatePlayerForLeave(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (players.contains(uuid) || returnLocations.containsKey(uuid)
                || originalHeldItems.containsKey(uuid) || originalGameModes.containsKey(uuid)) return true;
        if (!isGameInProgress() || level == null || player.serverLevel() != level || pos1 == null || pos2 == null) return false;
        double minX = Math.min(pos1.getX(), pos2.getX()) - 35.0;
        double maxX = Math.max(pos1.getX(), pos2.getX()) + 35.0;
        double minZ = Math.min(pos1.getZ(), pos2.getZ()) - 35.0;
        double maxZ = Math.max(pos1.getZ(), pos2.getZ()) + 35.0;
        double minY = Math.min(pos1.getY(), pos2.getY()) - 90.0;
        double maxY = Math.max(pos1.getY(), pos2.getY()) + 55.0;
        return player.getX() >= minX && player.getX() <= maxX
                && player.getZ() >= minZ && player.getZ() <= maxZ
                && player.getY() >= minY && player.getY() <= maxY;
    }

    public boolean isMatchParticipant(ServerPlayer player) {
        return isGameInProgress() && (players.contains(player.getUUID()) || canLocatePlayerForLeave(player));
    }

    /** True for the generated arena, spectator ring, pit and separate lobby footprint. */
    public boolean protectsLocation(ServerLevel candidateLevel, double x, double y, double z) {
        if (level == null || candidateLevel != level) return false;
        if (regionPos1 != null && regionPos2 != null) {
            return x >= Math.min(regionPos1.getX(), regionPos2.getX())
                    && x <= Math.max(regionPos1.getX(), regionPos2.getX()) + 1.0
                    && y >= Math.min(regionPos1.getY(), regionPos2.getY())
                    && y <= Math.max(regionPos1.getY(), regionPos2.getY()) + 1.0
                    && z >= Math.min(regionPos1.getZ(), regionPos2.getZ())
                    && z <= Math.max(regionPos1.getZ(), regionPos2.getZ()) + 1.0;
        }
        if (!lobbySet || pos1 == null || pos2 == null) return false;
        int floorY = pos1.getY();
        int floorMinX = Math.min(pos1.getX(), pos2.getX());
        int floorMaxX = Math.max(pos1.getX(), pos2.getX());
        int floorMinZ = Math.min(pos1.getZ(), pos2.getZ());
        int floorMaxZ = Math.max(pos1.getZ(), pos2.getZ());
        boolean arenaArea = x >= floorMinX - 14 && x <= floorMaxX + 14
                && z >= floorMinZ - 14 && z <= floorMaxZ + 14
                && y >= floorY - 18 && y <= floorY + 30;
        // ArenaGenerator builds a 64x56 lobby; lobbyX is its centre and lobbyZ is 20 blocks
        // from its rear edge. Include the roofless lobby volume and a small vertical margin.
        boolean lobbyArea = Math.abs(x - lobbyX) <= 40
                && z >= lobbyZ - 26 && z <= lobbyZ + 44
                && y >= lobbyY - 5 && y <= lobbyY + 30;
        return arenaArea || lobbyArea;
    }

    /** Stops a vanilla fall/void death; eliminate() also covers every other elimination route. */
    public boolean handleOutOfBoundsDeath(ServerPlayer player) {
        if (player == null || level == null || player.serverLevel() != level || !alive.contains(player.getUUID())
                || !isGameInProgress() || pos1 == null) return false;
        double eliminationY = "xmas".equals(id) ? pos1.getY() : pos1.getY() - 3.0;
        // Lucky Landing is strictly a fall rescue: never consume it for ordinary
        // eliminations, wrong-colour tiles, or death checks while still above the pit.
        if (player.getY() > eliminationY) return false;
        if (rescueWithLuckyLanding(player)) return true;
        // A fall/void death event can arrive before the regular arena tick. Revive the
        // player just enough for the normal elimination teleport to complete cleanly.
        if (player.getHealth() <= 0.0F) player.setHealth(1.0F);
        player.fallDistance = 0.0F;
        eliminate(player);
        return true;
    }

    /** A single authoritative rescue path shared by void checks and normal eliminations. */
    private boolean rescueWithLuckyLanding(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!luckyLanding.contains(uuid) || level == null) return false;
        // Prefer a currently solid tile of the target colour. If that tile was
        // already removed (or the floor is in a transition), fall back to any
        // surviving tile, then the captured original floor as a final safe pad.
        List<BlockPos> safeTiles = floorSnapshot.entrySet().stream()
                .filter(entry -> targetColor != null && BlockPartyColors.getColor(entry.getValue()) == targetColor)
                .map(Map.Entry::getKey)
                .filter(pos -> level.getBlockState(pos).blocksMotion()
                        && level.isEmptyBlock(pos.above()) && level.isEmptyBlock(pos.above(2)))
                .toList();
        if (safeTiles.isEmpty()) {
            safeTiles = floorSnapshot.keySet().stream()
                    .filter(pos -> level.getBlockState(pos).blocksMotion()
                            && level.isEmptyBlock(pos.above()) && level.isEmptyBlock(pos.above(2)))
                    .toList();
        }
        if (safeTiles.isEmpty()) {
            safeTiles = originalFloorSnapshot.keySet().stream()
                    .filter(pos -> level.isEmptyBlock(pos.above()) && level.isEmptyBlock(pos.above(2)))
                    .toList();
        }
        BlockPos rescue = safeTiles.isEmpty()
                ? (lastTargetContactPos.get(uuid) != null ? lastTargetContactPos.get(uuid) : pos1)
                : safeTiles.get(random.nextInt(safeTiles.size()));
        if (rescue == null) return false;

        // Restore the chosen tile if the fall phase has already removed it.
        BlockState rescueState = floorSnapshot.getOrDefault(rescue, originalFloorSnapshot.get(rescue));
        if (rescueState != null && !level.getBlockState(rescue).blocksMotion()) {
            level.setBlock(rescue, rescueState, 3);
        }
        luckyLanding.remove(uuid);
        pendingEliminations.remove(uuid);
        player.stopRiding();
        player.teleportTo(level, rescue.getX() + 0.5D, rescue.getY() + 1.05D,
                rescue.getZ() + 0.5D, player.getYRot(), player.getXRot());
        player.fallDistance = 0.0F;
        player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        player.setOnGround(true);
        player.hurtMarked = true;
        if (player.getHealth() <= 0.0F) player.setHealth(1.0F);
        sendSystemMessage(player, Component.literal("LUCKY LANDING reddet deg!")
                .withStyle(ChatFormatting.GREEN));
        playSound(ModSounds.POWERUP_PICKUP, SoundSource.PLAYERS, 0.8F, 1.2F);
        return true;
    }

    /** Fall damage is disabled for jump power-ups; Lucky Landing rescues on actual elimination. */
    public boolean shouldCancelFallDamage(ServerPlayer player) {
        if (player == null || !alive.contains(player.getUUID()) || !isGameInProgress()) return false;
        return player.hasEffect(MobEffects.JUMP) || leapFallProtection.contains(player.getUUID())
                || luckyLanding.contains(player.getUUID());
    }

    /** Consume one-use Leap protection after the landing event has been handled. */
    public void consumeLeapFallProtection(ServerPlayer player) {
        if (player != null) leapFallProtection.remove(player.getUUID());
    }

    private void enforceBlockPartyNeeds(MinecraftServer server) {
        for (UUID uuid : players) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || player.serverLevel() != level) continue;
            var food = player.getFoodData();
            if (food.getFoodLevel() != 20) food.setFoodLevel(20);
            if (food.getSaturationLevel() != 20.0F) food.setSaturation(20.0F);
            if (food.getExhaustionLevel() != 0.0F) food.setExhaustion(0.0F);

            // Once the match starts, the only permitted inventory item for active
            // dancers is the named target-colour concrete in its fixed centre slot.
            if (phase == Phase.TELEPORT_COUNTDOWN || phase == Phase.PREPARE || phase == Phase.FALL
                    || phase == Phase.WAITING_FOR_COLOR || phase == Phase.FINISHING) {
                boolean changed = false;
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    ItemStack stack = player.getInventory().getItem(slot);
                    boolean activePlayer = alive.contains(uuid);
                    boolean keepTarget = activePlayer && slot == TARGET_BLOCK_SLOT && isTargetColorBlock(stack);
                    // LEAP BOOST and the temporary PUMPKIN VISION helmet are the only
                    // permitted extra inventory items during an active match.
                    boolean keepLeapFeather = activePlayer && isLeapFeather(stack);
                    boolean keepPumpkinHelmet = activePlayer && slot == 39 && isPumpkinVisionHelmet(stack);
                    if (!stack.isEmpty() && !keepTarget && !keepLeapFeather && !keepPumpkinHelmet) {
                        player.getInventory().setItem(slot, ItemStack.EMPTY);
                        changed = true;
                    }
                }
                if (changed) player.inventoryMenu.broadcastChanges();
            }
        }
    }

    private void removeMobsFromProtectedArea() {
        if (level == null || !lobbySet || pos1 == null || pos2 == null) return;
        if (regionPos1 != null && regionPos2 != null) {
            AABB customArea = new AABB(
                    Math.min(regionPos1.getX(), regionPos2.getX()), Math.min(regionPos1.getY(), regionPos2.getY()),
                    Math.min(regionPos1.getZ(), regionPos2.getZ()),
                    Math.max(regionPos1.getX(), regionPos2.getX()) + 1.0,
                    Math.max(regionPos1.getY(), regionPos2.getY()) + 1.0,
                    Math.max(regionPos1.getZ(), regionPos2.getZ()) + 1.0);
            for (Mob mob : level.getEntitiesOfClass(Mob.class, customArea)) {
                if (!(mob instanceof no.bangerfabrikken.blockparty.podium.PodiumNpcEntity)) mob.discard();
            }
            return;
        }
        int minX = Math.min(pos1.getX(), pos2.getX()) - 14;
        int maxX = Math.max(pos1.getX(), pos2.getX()) + 14;
        int minZ = Math.min(pos1.getZ(), pos2.getZ()) - 14;
        int maxZ = Math.max(pos1.getZ(), pos2.getZ()) + 14;
        int floorY = pos1.getY();
        AABB arenaArea = new AABB(minX, floorY - 18, minZ, maxX + 1, floorY + 31, maxZ + 1);
        AABB lobbyArea = new AABB(lobbyX - 40, lobbyY - 5, lobbyZ - 26,
                lobbyX + 40, lobbyY + 31, lobbyZ + 45);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, arenaArea)) {
            if (!(mob instanceof no.bangerfabrikken.blockparty.podium.PodiumNpcEntity)) mob.discard();
        }
        for (Mob mob : level.getEntitiesOfClass(Mob.class, lobbyArea)) {
            if (!(mob instanceof no.bangerfabrikken.blockparty.podium.PodiumNpcEntity)) mob.discard();
        }
    }

    public boolean isConfigured() {
        return level != null && pos1 != null && pos2 != null && lobbySet;
    }

    public boolean isRunning() {
        return phase != Phase.WAITING;
    }

    /** Lobby controls are usable only before participants are teleported to the floor. */
    public boolean isLobbyControlPhase() {
        return phase == Phase.WAITING || phase == Phase.COUNTDOWN;
    }

    public void setCorner(int corner, BlockPos pos) {
        if (corner == 1) pos1 = pos.immutable();
        else pos2 = pos.immutable();
    }

    public void setRegionCorner(int corner, BlockPos pos) {
        if (corner == 1) regionPos1 = pos.immutable();
        else regionPos2 = pos.immutable();
    }

    public void setColorRingCorner(int corner, BlockPos pos) {
        if (corner == 1) colorRingPos1 = pos.immutable();
        else colorRingPos2 = pos.immutable();
    }

    public void setLobby(ServerPlayer player) {
        setLobby(player.serverLevel(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
    }

    public void setLobby(ServerLevel level, double x, double y, double z, float yaw, float pitch) {
        this.level = level;
        this.lobbyX = x;
        this.lobbyY = y;
        this.lobbyZ = z;
        this.lobbyYaw = yaw;
        this.lobbyPitch = pitch;
        this.lobbySet = true;
        refreshLobbyDisplays();
    }

    public boolean hasLobby() { return lobbySet; }
    public double getLobbyX() { return lobbyX; }
    public double getLobbyY() { return lobbyY; }
    public double getLobbyZ() { return lobbyZ; }
    public float getLobbyYaw() { return lobbyYaw; }
    public float getLobbyPitch() { return lobbyPitch; }

    /** /bp opens a lobby session; only the Nether Star enrolls the visitor in a match. */
    public void join(ServerPlayer player) {
        if (!isConfigured()) {
            sendSystemMessage(player, Component.literal("Arenaen er ikke ferdig konfigurert.").withStyle(ChatFormatting.RED));
            return;
        }
        UUID uuid = player.getUUID();
        boolean firstLobbyEntry = !returnLocations.containsKey(uuid);
        if (firstLobbyEntry) {
            // Close any chest/container opened before teleporting into the lobby. Otherwise
            // a stale menu could remain usable after the player inventory is cleared.
            player.closeContainer();
            originalGameModes.putIfAbsent(uuid, player.gameMode.getGameModeForPlayer());
            returnLocations.put(uuid, new ReturnLocation(player.serverLevel(), player.getX(), player.getY(),
                    player.getZ(), player.getYRot(), player.getXRot()));
            originalHeldItems.putIfAbsent(uuid, InventorySnapshot.capture(player));
            originalFoodStates.putIfAbsent(uuid, FoodSnapshot.capture(player));
            player.stopUsingItem();
            player.getInventory().clearContent();
            player.inventoryMenu.broadcastChanges();
        }
        applyVisualUpgrade();
        teleportToLobby(player);
        ensureLobbyItems(player);
        int lobbySelection = players.contains(uuid) ? 0 : 4;
        player.getInventory().selected = lobbySelection;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(lobbySelection));
        player.inventoryMenu.broadcastChanges();
        showLobbyStatsSidebar(player);
        if (firstLobbyEntry && "xmas".equals(id)) {
            sendMusicControl(player, XMAS_AMBIENT_SOUND, MusicControlPayload.LOOP);
        }
        sendSystemMessage(player, Component.literal("Velkommen til BlockParty!")
                .withStyle(ChatFormatting.GREEN));
        sendSystemMessage(player, Component.literal("Trykk på Nether Star for å bli med!")
                .withStyle(ChatFormatting.GREEN));
        sendLiveMusicLink(player);
        if (firstLobbyEntry) announceLobbyJoin(player);
    }

    /** Announce a first-time lobby entry, identifying which map lobby the player joined. */
    private void announceLobbyJoin(ServerPlayer joiningPlayer) {
        if (level == null || level.getServer() == null) return;
        String lobbyName = "xmas".equals(id) ? "XMAS" : "CLASSIC";
        Component announcement = Component.literal(joiningPlayer.getName().getString())
                .withStyle(ChatFormatting.GREEN)
                .append(Component.literal(" ble med i BlockParty " + lobbyName + "-lobbyen.")
                        .withStyle(ChatFormatting.YELLOW));
        Component invitation = Component.literal("Bli med du også! ")
                .withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("/bp").withStyle(ChatFormatting.YELLOW));
        level.getServer().getPlayerList().broadcastSystemMessage(announcement, false);
        level.getServer().getPlayerList().broadcastSystemMessage(invitation, false);
    }

    /** Tell lobby visitors where they can listen to the live match soundtrack. */
    private void sendLiveMusicLink(ServerPlayer player) {
        Component link = Component.literal("https://helsemidtnorge.no")
                .withStyle(style -> style.withUnderlined(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, "https://helsemidtnorge.no")));
        sendSystemMessage(player, Component.literal("Vil du høre musikken? Gå inn på ")
                .append(link).append(Component.literal("!")));
    }

    /** Explicit match registration, triggered only by the lobby Nether Star. */
    public void registerForGame(ServerPlayer player) {
        UUID uuid = player.getUUID();
        if (!returnLocations.containsKey(uuid) || !isInsideBlockPartyArea(player)) {
            sendSystemMessage(player, Component.literal("Bruk /bp for å gå til lobbyen først.").withStyle(ChatFormatting.RED));
            return;
        }
        if (players.contains(uuid)) {
            sendSystemMessage(player, Component.literal("Du er allerede påmeldt neste BlockParty-match.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (phase != Phase.WAITING && phase != Phase.COUNTDOWN) {
            sendSystemMessage(player, Component.literal(
                    "Matchen er allerede i gang! Vent til neste match åpner for påmelding, og prøv igjen da.")
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        if (players.size() >= MAX_PLAYERS) {
            sendSystemMessage(player, Component.literal("Denne kampen er full (maks " + MAX_PLAYERS + " spillere).")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        players.add(uuid);
        unlockMusicVotingAfterStar(player);
        ensureLobbyItems(player);
        player.getInventory().selected = 0;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        player.inventoryMenu.broadcastChanges();
        refreshLobbyDisplays();
        sendSystemMessage(player, Component.literal("Skriv /bp leaderboard for å se topplisten.")
                .withStyle(ChatFormatting.YELLOW));
        broadcast(Component.literal(player.getName().getString() + " meldte seg på! (" + players.size() + "/" + MAX_PLAYERS + ")")
                .withStyle(ChatFormatting.YELLOW));
    }

    public void leave(ServerPlayer player, boolean teleport) {
        UUID uuid = player.getUUID();
        // A manual/early exit must cancel any remaining podium freeze before teleporting.
        boolean wasPodiumFrozen = podiumFreezeTicks.remove(uuid) != null;
        wasPodiumFrozen |= podiumFreezePositions.remove(uuid) != null;
        if (wasPodiumFrozen) {
            player.setNoGravity(false);
            player.setDeltaMovement(0.0, 0.0, 0.0);
        }
        // Treat any retained session snapshot as membership too. This protects /bp leave
        // if the live-player set ever gets out of sync during a phase transition.
        boolean wasMember = players.contains(uuid) || returnLocations.containsKey(uuid)
                || originalHeldItems.containsKey(uuid) || originalGameModes.containsKey(uuid)
                || originalFoodStates.containsKey(uuid)
                || canLocatePlayerForLeave(player);
        if (wasMember && activeMusicId != null) {
            PacketDistributor.sendToPlayer(player,
                    new MusicControlPayload(activeMusicId, MusicControlPayload.STOP));
        }
        if (wasMember && "xmas".equals(id)) {
            sendMusicControl(player, XMAS_AMBIENT_SOUND, MusicControlPayload.STOP);
        }
        clearPlayerRoundPowerUps(player);
        if (ACTIVE_LOBBY_STATS_VIEWERS.remove(uuid)) {
            player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, null));
        }
        players.remove(uuid);
        preferredGameModes.remove(uuid);
        alive.remove(uuid);
        eliminatedPlayers.remove(uuid);
        pendingEliminations.remove(uuid);
        removeLobbyItemsFromInventory(player);
        fullLobbyInventoryNotices.remove(uuid);
        musicVotes.remove(uuid);
        musicVotingUnlocked.remove(uuid);
        // Move the player back to the saved Survival location before restoring the
        // original inventory. This makes the final armor/offhand/inventory sync happen
        // after any dimension/position transition, while the lobby itself stays BP-only.
        if (teleport && wasMember) {
            ReturnLocation origin = returnLocations.remove(uuid);
            if (origin != null) {
                player.teleportTo(origin.level(), origin.x(), origin.y(), origin.z(), origin.yaw(), origin.pitch());
            } else {
                sendSystemMessage(player, Component.literal("Returposisjonen din ble ikke funnet. Du er ikke teleportert til lobbyen.")
                        .withStyle(ChatFormatting.RED));
            }
        } else if (wasMember && !teleport) {
            returnLocations.remove(uuid);
        }
        restorePlayerState(player);

        if (wasMember) {

            if (phase == Phase.COUNTDOWN && players.isEmpty()) {
                phase = Phase.WAITING;
                timerTicks = 0;
            } else if (isGameInProgress() && alive.isEmpty()) {
                declareWinner();
            } else if (isGameInProgress() && !soloMode && alive.size() == 1) {
                declareWinner();
            }
        }
    }

    public void handleLogout(ServerPlayer player) {
        lobbyStatsObjectivesKnownByClient.remove(player.getUUID());
        ACTIVE_LOBBY_STATS_VIEWERS.remove(player.getUUID());
        podiumFreezeTicks.remove(player.getUUID());
        podiumFreezePositions.remove(player.getUUID());
        player.setNoGravity(false);
        // Restore the pre-BlockParty snapshot before the server saves disconnecting player data.
        // This also persists the original return location instead of the arena position.
        leave(player, true);
    }

    public void startSolo(ServerPlayer player) {
        if (!players.contains(player.getUUID())) {
            throw new IllegalStateException("Du må være påmeldt i arenaen før du kan starte Solo Mode.");
        }
        if (players.size() != 1) {
            throw new IllegalStateException("Solo Mode er bare tilgjengelig når du er helt alene i lobbyen. Dere må spille sammen når to eller flere er påmeldt.");
        }
        if (phase != Phase.WAITING && phase != Phase.COUNTDOWN) {
            throw new IllegalStateException("Arenaen har allerede startet. Vent til spillet er ferdig.");
        }
        start(player.getServer());
    }

    /** Starts a complete match rehearsal while the administrator remains in the lobby. */
    public void startDebug(MinecraftServer server, ServerPlayer controller) {
        if (controller == null || !players.contains(controller.getUUID())) {
            throw new IllegalStateException("Du må være påmeldt i arenaens lobby før du starter Debug Mode.");
        }
        if (phase != Phase.WAITING && phase != Phase.COUNTDOWN && phase != Phase.TELEPORT_COUNTDOWN) {
            throw new IllegalStateException("Arenaen kjører allerede.");
        }
        debugMode = true;
        debugBotId = UUID.randomUUID();
        try {
            start(server);
        } catch (RuntimeException exception) {
            debugMode = false;
            debugBotId = null;
            throw exception;
        }
        broadcast(Component.literal("DEBUG MODE: Matchen kjøres uten dansere. Musikk, lys og runder testes automatisk; ingen statistikk registreres.")
                .withStyle(ChatFormatting.AQUA));
    }

    public void start(MinecraftServer server) {
        if (phase != Phase.WAITING && phase != Phase.COUNTDOWN && phase != Phase.TELEPORT_COUNTDOWN) {
            throw new IllegalStateException("Arenaen kjører allerede.");
        }
        players.removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
        if (players.isEmpty()) {
            throw new IllegalStateException("Ingen tilkoblede spillere er med i arenaen.");
        }

        // Defensive reset at match start as well as match end: every match gets
        // a fresh allowance of three distinct song selections per player.
        musicVoteChanges.clear();

        long memoryVotes = players.stream()
                .filter(uuid -> preferredGameModes.get(uuid) == GameMode.MEMORY)
                .count();
        long classicVotes = players.stream()
                .filter(uuid -> preferredGameModes.get(uuid) == GameMode.CLASSIC)
                .count();
        long hardcoreVotes = players.stream()
                .filter(uuid -> preferredGameModes.get(uuid) == GameMode.HARDCORE)
                .count();
        gameMode = selectWinningGameMode(classicVotes, memoryVotes, hardcoreVotes);
        broadcast(Component.literal(getGameModeName(gameMode) + " vant avstemningen!")
                .withStyle(ChatFormatting.YELLOW));
        // Keep mode votes through the lobby countdown so the combined GUI remains usable.

        applyVisualUpgrade();
        Podium2Manager.clearResults(level.getServer());
        clearWinnerPodiumAtDjBooth();
        lastPodium.clear();
        lastPodiumPlayers.clear();
        captureFloor();
        // Recalculate the target screen from the stored floor corners. This repairs stale
        // display coordinates saved by earlier builds without rebuilding the whole arena.
        if (!customDisplayPosition && !"xmas".equals(id)) {
            int screenCenterX = Math.min(pos1.getX(), pos2.getX()) + (Math.abs(pos2.getX() - pos1.getX()) + 1) / 2;
            int screenFloorY = pos1.getY();
            int screenNorthZ = Math.min(pos1.getZ(), pos2.getZ()) - 9;
            displayCenter = new BlockPos(screenCenterX, screenFloorY + 11, screenNorthZ);
            targetDisplayYaw = 0.0F;
        }
        updateArenaWelcomeDisplay();
        alive.clear();
        if (debugMode && debugBotId != null) alive.add(debugBotId);
        else alive.addAll(players);
        eliminatedPlayers.clear();
        pendingEliminations.clear();
        lastEliminatedPlayer = null;
        points.clear();
        matchProgressionPoints.clear();
        powerupsCollected.clear();
        leapFallProtection.clear();
        extendedPowerupExpiryRounds.clear();
        fakeDisplayedColors.clear();
        pumpkinVisionPlayers.clear();
        pumpkinVisionExpiryTicks.clear();
        panicModePlayers.clear();
        for (UUID uuid : players) {
            points.put(uuid, 0);
            matchProgressionPoints.put(uuid, 0);
            powerupsCollected.put(uuid, 0);
        }
        round = 0;
        previousTargetColor = null;
        secondaryTargetColor = null;
        activeRoundEvent = RoundEvent.NONE;
        lastRoundEvent = RoundEvent.NONE;
        nextEventRound = 3;
        roundEventElapsedTicks = 0;
        rainbowSwitchesRemaining = 0;
        rainbowSwitchDelayTicks = 0;
        rainbowRushColors.clear();
        invisibleColorsHidden = false;
        previousPattern = -1;
        soloMode = debugMode || players.size() == 1;
        activeBeacons.clear();
        lastPowerupRound = -10;
        colorRainCharges = 0;
        pendingColorRainBlocks.clear();
        stopMusic();
        selectedMusicTrackId = selectWinningSong();
        specialScreenTicks = 0;
        if (selectedMusicWasRandom) {
            broadcast(Component.literal("Random sang vant!").withStyle(ChatFormatting.GREEN));
        } else {
            broadcast(Component.literal("Sangavstemningen er avsluttet!").withStyle(ChatFormatting.GREEN));
        }

        for (UUID uuid : players) {
            ServerPlayer participant = server.getPlayerList().getPlayer(uuid);
            if (participant != null) {
                if (participant.containerMenu instanceof MusicVotingMenu
                        || participant.containerMenu instanceof GameModeMenu) {
                    participant.closeContainer();
                }
                // Song voting closes as soon as the lobby countdown starts.
                removeMusicVotingBookFromInventory(participant);
            }
        }
        phase = Phase.COUNTDOWN;
        timerTicks = START_COUNTDOWN_TICKS;
        hideLobbyLeaderboard();
        broadcastActionBar(Component.literal("SPILLET STARTER OM  10  SEKUNDER")
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        playSound(ModSounds.ROUND_START, SoundSource.PLAYERS, 0.7F, 1.0F);
    }

    private void beginMatch(MinecraftServer server) {
        preferredGameModes.clear();
        matchStartTick = scoreboardTick;
        matchStartPersonalBest.clear();
        personalBestNotified.clear();
        for (UUID uuid : players) matchStartPersonalBest.put(uuid, PlayerStatsManager.getRecord(uuid).personalBest());
        // The lobby countdown has ended; players are teleported before the final countdown.
        for (UUID uuid : new ArrayList<>(alive)) {
            if (debugMode && uuid.equals(debugBotId)) continue;
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                alive.remove(uuid);
                continue;
            }
            AchievementManager.record(player, "mode:" + gameMode.name(), 1);
            AchievementManager.record(player, "map:" + id, 1);
            removeLobbyItemsFromInventory(player);
            player.getInventory().clearContent();
            player.setGameMode(GameType.ADVENTURE);
            teleportToRandomFloorTile(player);
        }
        if (alive.isEmpty()) {
            declareWinner();
            return;
        }
        // Snapshot the actual Survival-world time only after everyone has arrived.
        // The lobby countdown therefore never changes or rewinds the world clock.
        if (originalDayTime == Long.MIN_VALUE) {
            originalDayTime = level.getDayTime();
            originalDaylightCycle = level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
            originalWeatherCycle = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        }
        long dayStart = originalDayTime - Math.floorMod(originalDayTime, 24_000L);
        // All matches use Minecraft time 16000 (night). Freeze it for the whole match
        // and restore the world's original time and gamerules when the match ends.
        teleportSunsetEndTime = dayStart + 16_000L;
        if ("xmas".equals(id)) {
            teleportSunsetStartTime = teleportSunsetEndTime;
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            level.setDayTime(teleportSunsetEndTime);
        } else {
            teleportSunsetStartTime = originalDayTime;
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.setDayTime(teleportSunsetStartTime);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            level.setWeatherParameters(20 * 60 * 60, 0, false, false);
        }

        hideLobbyLeaderboard();
        hideLobbyStatsSidebar(server);
        showScoreboard(server);
        phase = Phase.TELEPORT_COUNTDOWN;
        boolean daseduftOpening = "daseduft_i_luften".equals(selectedMusicTrackId);
        // The spoken-count-in track uses its own countdown and is scheduled separately.
        timerTicks = daseduftOpening ? 50 : TELEPORT_COUNTDOWN_TICKS;
        if (daseduftOpening) {
            startDaseduftTeleportCountIn();
        } else {
            scheduleMusicForMatchStart();
        }
        for (UUID uuid : alive) {
            ServerPlayer participant = server.getPlayerList().getPlayer(uuid);
            if (participant != null) PacketDistributor.sendToPlayer(participant, new BlockPartyHudPayload(true));
        }
        if (!daseduftOpening) {
            for (UUID uuid : alive) {
                ServerPlayer p = server.getPlayerList().getPlayer(uuid);
                if (p == null) continue;
                p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 20, 5));
                p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("5").withStyle(ChatFormatting.GREEN)));
                p.connection.send(new ClientboundSetSubtitleTextPacket(Component.empty()));
            }
        }
    }

    public void refreshLobbyDisplays() {
        refreshLobbyLeaderboard();
        refreshDjScreen();
        refreshWinnerPodium();
    }

    /**
     * Automatic legacy arena visual upgrades are intentionally disabled.
     *
     * Existing arenas may contain hand-built layouts. No join, tick, reload or
     * match transition is allowed to paste generated arena structures over them.
     * Full generation remains available only through the explicit /bp generate
     * command for a brand-new arena ID.
     */
    public void applyVisualUpgrade() {
        // Deliberate no-op: never auto-paste legacy structures into an existing arena.
        visualUpgradeApplied = true;
    }

    private void refreshWinnerPodium() {
        if (level == null || !lobbySet) return;
        // Xmas has no winner podium. Also clean up any podium left by an older build.
        if ("xmas".equals(id)) clearWinnerPodiumAtDjBooth();
        // Podium is hidden during waiting and gameplay; it is built at the DJ booth after a match.
        int centerX = (int) Math.floor(lobbyX);
        int floorY = (int) Math.floor(lobbyY) - 1;
        int oldZ = (int) Math.floor(lobbyZ) + 8;
        int oldX = centerX - 28;
        String tag = "bp_podium_" + id;
        AABB oldArea = new AABB(oldX - 5, floorY, oldZ - 3, oldX + 6, floorY + 8, oldZ + 3);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, oldArea,
                entity -> entity.getTags().contains(tag))) old.discard();
        for (int x = oldX - 3; x <= oldX + 3; x++) {
            for (int z = oldZ - 1; z <= oldZ + 1; z++) {
                for (int y = floorY; y <= floorY + 2; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    Block block = level.getBlockState(pos).getBlock();
                    if (block == Blocks.IRON_BLOCK || block == Blocks.GOLD_BLOCK || block == Blocks.COPPER_BLOCK) {
                        // The previous podium used to occupy this side bay; replace its base with flooring.
                        level.setBlock(pos, y == floorY ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                                : Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    private void buildWinnerPodiumAtDjBooth() {
        if (level == null || !lobbySet || lastPodium.isEmpty() || "xmas".equals(id)) return;
        podiumDisplayTicks = 0;
        int centerX = podiumCenter == null ? (int) Math.floor(lobbyX) : podiumCenter.getX();
        int floorY = podiumCenter == null ? (int) Math.floor(lobbyY) - 1 : podiumCenter.getY() - 1;
        int lobbyMaxZ = (int) Math.floor(lobbyZ) + 35;
        int boothZ = lobbyMaxZ - 8;
        int podiumZ = podiumCenter == null ? boothZ - 5 : podiumCenter.getZ(); // custom position is where the admin stands
        String tag = "bp_podium_" + id;
        AABB area = new AABB(centerX - 8, floorY, podiumZ - 4, centerX + 8, floorY + 8, podiumZ + 4);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(tag))) old.discard();
        int[] heights = {1, 2, 1};
        Block[] blocks = {Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.COPPER_BLOCK};
        for (int i = 0; i < 3; i++) {
            int x = centerX - 2 + i * 2;
            for (int h = 0; h < heights[i]; h++) {
                BlockPos podiumBlock = new BlockPos(x, floorY + h, podiumZ);
                podiumFloorSnapshot.putIfAbsent(podiumBlock.immutable(), level.getBlockState(podiumBlock));
                level.setBlock(podiumBlock, blocks[i].defaultBlockState(), 3);
            }
        }

        BlockPartyText.spawnTextDisplay(level, centerX + 0.5, floorY + 5.4, podiumZ - 1.2,
                180.0F, Component.literal("BLOCKPARTY-VINNER")
                        .withStyle(ChatFormatting.YELLOW), 1.1F, tag);
        for (int i = 0; i < 3; i++) {
            String line = i < lastPodium.size() ? (i + 1) + ". " + lastPodium.get(i) : (i + 1) + ". —";
            ChatFormatting colour = i == 0 ? ChatFormatting.GREEN : i == 1 ? ChatFormatting.YELLOW : ChatFormatting.WHITE;
            BlockPartyText.spawnTextDisplay(level, centerX + 0.5, floorY + 4.1 - i * 0.8,
                    podiumZ - 1.2, 180.0F, Component.literal(line).withStyle(colour),
                    0.78F, tag);
        }
    }

    private void clearWinnerPodiumAtDjBooth() {
        podiumDisplayTicks = 0;
        if (level == null || !lobbySet) return;
        int centerX = podiumCenter == null ? (int) Math.floor(lobbyX) : podiumCenter.getX();
        int floorY = podiumCenter == null ? (int) Math.floor(lobbyY) - 1 : podiumCenter.getY() - 1;
        int podiumZ = podiumCenter == null ? (int) Math.floor(lobbyZ) + 22 : podiumCenter.getZ();
        String tag = "bp_podium_" + id;
        AABB area = new AABB(centerX - 8, floorY, podiumZ - 4, centerX + 8, floorY + 8, podiumZ + 4);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(tag))) old.discard();
        // Restore the exact blocks the podium covered instead of leaving holes in the lobby.
        if (!podiumFloorSnapshot.isEmpty()) {
            for (Map.Entry<BlockPos, BlockState> entry : podiumFloorSnapshot.entrySet()) {
                level.setBlock(entry.getKey(), entry.getValue(), 3);
            }
            podiumFloorSnapshot.clear();
        } else {
            // Backwards-compatible cleanup for podiums created before floor snapshots existed.
            int[] heights = {1, 2, 1};
            for (int i = 0; i < 3; i++) {
                BlockPos base = new BlockPos(centerX - 2 + i * 2, floorY, podiumZ);
                for (int h = 0; h < heights[i]; h++) {
                    BlockPos pos = base.above(h);
                    Block block = level.getBlockState(pos).getBlock();
                    if (block == Blocks.IRON_BLOCK || block == Blocks.GOLD_BLOCK || block == Blocks.COPPER_BLOCK) {
                        level.setBlock(pos, h == 0 ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                                : Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    /** Places each of the top three players on the matching physical podium block. */
    private void teleportPlayerToPodium(ServerPlayer player, int rank) {
        if (player == null || level == null || !lobbySet || rank < 0 || rank >= 3 || "xmas".equals(id)) return;
        int[] podiumOffsets = {0, -2, 2};
        int[] podiumHeights = {2, 1, 1};
        int centerX = podiumCenter == null ? (int) Math.floor(lobbyX) : podiumCenter.getX();
        int floorY = podiumCenter == null ? (int) Math.floor(lobbyY) - 1 : podiumCenter.getY() - 1;
        int podiumZ = podiumCenter == null ? (int) Math.floor(lobbyZ) + 22 : podiumCenter.getZ();
        BlockPos spawn = new BlockPos(centerX + podiumOffsets[rank], floorY + podiumHeights[rank], podiumZ);
        player.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 180.0F, 0.0F);
        player.setDeltaMovement(0.0, 0.0, 0.0);
        player.setNoGravity(true);
        podiumFreezeTicks.put(player.getUUID(), 100);
        podiumFreezePositions.put(player.getUUID(), spawn);
        String placementMessage = switch (rank) {
            case 0 -> "Du tok 1. plass! Gratulerer! :D";
            case 1 -> "Du tok 2. plass! Ikke så verst!";
            default -> "Du tok 3. plass! Bedre lykke neste gang";
        };
        ChatFormatting colour = rank == 0 ? ChatFormatting.GREEN : rank == 1 ? ChatFormatting.YELLOW : ChatFormatting.WHITE;
        sendSystemMessage(player, Component.literal(placementMessage)
                .withStyle(colour));
    }

    private void tickWinnerPodiumFreeze(MinecraftServer server) {
        for (UUID uuid : new HashSet<>(podiumFreezeTicks.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            Integer remaining = podiumFreezeTicks.get(uuid);
            BlockPos spawn = podiumFreezePositions.get(uuid);
            if (player == null || remaining == null || spawn == null) {
                podiumFreezeTicks.remove(uuid);
                podiumFreezePositions.remove(uuid);
                continue;
            }
            player.setNoGravity(true);
            player.setPos(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
            player.setDeltaMovement(0.0, 0.0, 0.0);
            if (remaining <= 1) {
                podiumFreezeTicks.remove(uuid);
                podiumFreezePositions.remove(uuid);
                player.setNoGravity(false);
                player.setDeltaMovement(0.0, 0.0, 0.0);
                // The exit control only becomes available once the podium lock is fully released.
                ensureLeaveLobbyItem(player);
                player.inventoryMenu.broadcastChanges();
                sendSystemMessage(player, Component.literal("Du kan nå bevege deg fritt i lobbyen!")
                        .withStyle(ChatFormatting.GREEN));
            } else {
                podiumFreezeTicks.put(uuid, remaining - 1);
            }
        }
    }

    private void refreshDjScreen() {
        if (level == null || !lobbySet) return;
        if (manuallyConfigured && lobbyScreenCenter == null) return;
        String tag = "bp_dj_" + id;
        boolean xmasScreen = "xmas".equals(id);
        List<Track> catalogue = MusicTrackManager.getTracks(id);
        if (xmasScreen) {
            // Redraw only when the phase, playlist, or vote state actually changes.
            String signature = phase.name() + "|" + catalogue + "|" + musicVotes;
            if (signature.equals(lastXmasDjScreenSignature)) return;
            AABB fullMap = new AABB(lobbyX - 75, lobbyY - 30, lobbyZ - 125,
                    lobbyX + 75, lobbyY + 45, lobbyZ + 45);
            if (phase != Phase.WAITING && phase != Phase.COUNTDOWN) {
                for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, fullMap,
                        entity -> entity.getTags().contains(tag)
                                || entity.getTags().stream().anyMatch(t -> t.startsWith("bp_dj_" + id)))) old.discard();
                lastXmasDjScreenSignature = signature;
                return;
            }
        }

        boolean customScreen = lobbyScreenCenter != null;
        int centerX = customScreen ? lobbyScreenCenter.getX() : (int) Math.floor(lobbyX);
        int screenBaseY = customScreen ? lobbyScreenCenter.getY() : (int) Math.floor(lobbyY) + 9;
        if (xmasScreen) screenBaseY += 4;
        int wallZ = customScreen ? lobbyScreenCenter.getZ() : (int) Math.floor(lobbyZ) + 35;
        float screenYaw = customScreen ? lobbyScreenYaw : 180.0F;
        BlockPos anchor = new BlockPos(centerX, screenBaseY, wallZ);
        if (!level.hasChunkAt(anchor)) return;

        double yawRadians = Math.toRadians(screenYaw);
        double rightX = -Math.cos(yawRadians);
        double rightZ = -Math.sin(yawRadians);
        double frontX = -Math.sin(yawRadians);
        double frontZ = Math.cos(yawRadians);
        double frontOffset = 0.72;
        java.util.function.DoubleFunction<double[]> screenPoint = offset -> new double[]{
                centerX + rightX * offset + frontX * frontOffset,
                wallZ + rightZ * offset + frontZ * frontOffset};

        // Compact song board: one header plus a column-major list, capped at
        // seven blocks tall. Song 01 starts in the leftmost column; numbering
        // continues downward, then resumes at the top of the next column.
        AABB area = new AABB(centerX - 24, screenBaseY - 9, wallZ - 24,
                centerX + 24, screenBaseY + 3, wallZ + 24);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(tag)
                        || entity.getTags().stream().anyMatch(t -> t.startsWith("bp_dj_" + id)))) old.discard();

        double[] heading = screenPoint.apply(0.0);
        BlockPartyText.spawnTextDisplay(level, heading[0], screenBaseY + 0.20, heading[1],
                screenYaw, Component.literal("BLOCKPARTY  •  MUSIC VOTING")
                        .withStyle(ChatFormatting.YELLOW), 0.82F, tag);

        if (!catalogue.isEmpty()) {
            final int maxRows = 14;
            int rows = Math.min(maxRows, catalogue.size());
            int columns = (catalogue.size() + rows - 1) / rows;
            double columnSpacing = columns <= 2 ? 7.0 : columns == 3 ? 5.5 : 4.5;
            double rowSpacing = 0.43;
            for (int i = 0; i < catalogue.size(); i++) {
                int column = i / rows;
                int row = i % rows;
                Track track = catalogue.get(i);
                long votes = musicVotes.values().stream().filter(track.id()::equals).count();
                // Text displays are viewed from the opposite side of the local right axis;
                // invert the offset so column 0 is physically on the viewer's left.
                double columnOffset = -((column - (columns - 1) / 2.0) * columnSpacing);
                double y = screenBaseY - 0.95 - row * rowSpacing;
                Component line = Component.literal(String.format(Locale.ROOT, "%02d  ", i + 1))
                        .withStyle(ChatFormatting.YELLOW)
                        .append(MusicTrackManager.displayNameComponent(track.name())
                                .withStyle(ChatFormatting.WHITE))
                        .append(Component.literal("  •  " + votes)
                                .withStyle(ChatFormatting.GREEN));
                double[] point = screenPoint.apply(columnOffset);
                float scale = columns >= 4 ? 0.40F : columns == 3 ? 0.46F : 0.54F;
                BlockPartyText.spawnTextDisplay(level, point[0], y, point[1],
                        screenYaw, line, scale, tag);
            }
        } else {
            BlockPartyText.spawnTextDisplay(level, heading[0], screenBaseY - 1.1, heading[1],
                    screenYaw, Component.literal("INGEN LÅTER REGISTRERT")
                            .withStyle(ChatFormatting.GRAY), 0.52F, tag);
        }

        if (xmasScreen) {
            lastXmasDjScreenSignature = phase.name() + "|" + catalogue + "|" + musicVotes;
        }
    }

    private Track mostVotedTrack() {
        List<Track> tracks = MusicTrackManager.getTracks(id);
        if (tracks.isEmpty() || musicVotes.isEmpty()) return null;
        return tracks.stream().max(java.util.Comparator.comparingLong(track ->
                musicVotes.values().stream().filter(track.id()::equals).count())).orElse(null);
    }


    private void tickMusicEffects() {
        if (level == null || musicPaused) return;
        if (musicScheduledStartAtEpochMillis > 0L) {
            if (System.currentTimeMillis() < musicScheduledStartAtEpochMillis) return;
            musicScheduledStartAtEpochMillis = 0L;
            // Start the server-side song clock on the tick after the shared start instant.
            return;
        }
        if (musicStartDelayTicks > 0) {
            if (--musicStartDelayTicks == 0) {
                Track delayedTrack = selectedMusicTrackId == null ? null : MusicTrackManager.get(id, selectedMusicTrackId);
                if (delayedTrack != null) {
                    activeMusicId = delayedTrack.soundId();
                    musicTicksRemaining = delayedTrack.durationTicks();
                    musicFinished = false;
                    daseduftCountdownElapsedTicks = 0;
                    // Give the website time to preload the OGG, then start Minecraft and
                    // the Cloudflare timeline against this exact shared wall-clock instant.
                    long sharedStartAt = System.currentTimeMillis() + 6_000L;
                    sendMusicControl(MusicControlPayload.PLAY, sharedStartAt);
                    LiveMusicSync.play(id, delayedTrack, sharedStartAt);
                    musicTicksRemaining = delayedTrack.durationTicks();
                    BlockPartyMod.LOGGER.info("Starting '{}' on the spoken count-in.", delayedTrack.name());
                }
            }
            return;
        }
        if (activeMusicId == null || selectedMusicTrackId == null) return;
        if (musicTicksRemaining > 0 && --musicTicksRemaining == 0) {
            // The match always has 25 rounds. Restart short tracks instead of
            // allowing the remaining rounds to continue in silence.
            Track track = MusicTrackManager.get(id, selectedMusicTrackId);
            if (track == null) {
                sendMusicControl(MusicControlPayload.STOP);
                LiveMusicSync.stop(id);
                activeMusicId = null;
                musicFinished = true;
                musicPaused = false;
                return;
            }
            long sharedStartAt = System.currentTimeMillis() + 750L;
            scheduleTrackPlayback(track, sharedStartAt);
            BlockPartyMod.LOGGER.info("Looping BlockParty track '{}' for the remaining match rounds at {}.",
                    track.name(), sharedStartAt);
        }
    }

    private void setDjLights(boolean lit) {
        if (level == null) return;
        // Stadium lighting is permanent; music effects must never black out the arena.
        for (BlockPos pos : musicLightPositions) {
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.REDSTONE_LAMP)) {
                level.setBlock(pos, state.setValue(RedstoneLampBlock.LIT, true), 3);
            }
        }
    }

    private void captureArenaAccents() {
        originalArenaAccentSnapshot.clear();
        musicLightPositions.clear();
        if (level == null || colorRingPos1 == null || colorRingPos2 == null) return;

        // Only the explicitly selected white-concrete indicator frame may change
        // colour during a round. Never scan the surrounding stadium: that used to
        // capture lobby/spectator flooring, the display wall and unrelated builds.
        int ringMinX = Math.min(colorRingPos1.getX(), colorRingPos2.getX());
        int ringMaxX = Math.max(colorRingPos1.getX(), colorRingPos2.getX());
        int ringMinY = Math.min(colorRingPos1.getY(), colorRingPos2.getY());
        int ringMaxY = Math.max(colorRingPos1.getY(), colorRingPos2.getY());
        int ringMinZ = Math.min(colorRingPos1.getZ(), colorRingPos2.getZ());
        int ringMaxZ = Math.max(colorRingPos1.getZ(), colorRingPos2.getZ());
        long ringVolume = (long) (ringMaxX - ringMinX + 1)
                * (ringMaxY - ringMinY + 1) * (ringMaxZ - ringMinZ + 1);

        if (ringVolume > 100_000L) {
            BlockPartyMod.LOGGER.warn("Colour ring selection for arena '{}' is too large ({} blocks); skipping it.", id, ringVolume);
            return;
        }

        // Only the two specified world-height courses are colour indicators.
        // A block is eligible only if it is WHITE_CONCRETE at capture time.
        // Every other height and every non-white block is left completely alone.
        for (int x = ringMinX; x <= ringMaxX; x++) {
            for (int y : new int[]{249, 250}) {
                for (int z = ringMinZ; z <= ringMaxZ; z++) {
                    BlockPos ringBlock = new BlockPos(x, y, z);
                    BlockState ringState = level.getBlockState(ringBlock);
                    if (ringState.is(Blocks.WHITE_CONCRETE)) {
                        originalArenaAccentSnapshot.put(ringBlock.immutable(), Blocks.WHITE_CONCRETE.defaultBlockState());
                    }
                }
            }
        }
    }

    /**
     * The generated main arena screen is a 3-block-deep black-concrete panel.
     * Its centre is persisted as displayCenter at the front face of the panel.
     */
    private boolean isInsideMainArenaScreenPanel(BlockPos pos) {
        if (displayCenter == null || "xmas".equals(id)) return false;
        int arenaSize = Math.abs(pos2.getX() - pos1.getX()) + 1;
        int signWidth = Math.min(80, arenaSize + 12);
        int halfPanel = signWidth / 2 + 1;
        return pos.getX() >= displayCenter.getX() - halfPanel
                && pos.getX() <= displayCenter.getX() + halfPanel
                && pos.getY() >= displayCenter.getY() - 6
                && pos.getY() <= displayCenter.getY() + 7
                && pos.getZ() >= displayCenter.getZ() - 2
                && pos.getZ() <= displayCenter.getZ();
    }

    /** Repairs the fixed black screen surface if a previous build recoloured it. */
    private void restoreMainArenaScreenPanel() {
        if (displayCenter == null || "xmas".equals(id)) return;
        int arenaSize = Math.abs(pos2.getX() - pos1.getX()) + 1;
        int signWidth = Math.min(80, arenaSize + 12);
        int halfPanel = signWidth / 2 + 1;
        for (int x = displayCenter.getX() - halfPanel; x <= displayCenter.getX() + halfPanel; x++) {
            for (int y = displayCenter.getY() - 6; y <= displayCenter.getY() + 7; y++) {
                for (int z = displayCenter.getZ() - 2; z <= displayCenter.getZ(); z++) {
                    BlockPos panel = new BlockPos(x, y, z);
                    BlockState current = level.getBlockState(panel);
                    if (isArenaColorAccent(current)) {
                        level.setBlock(panel, Blocks.BLACK_CONCRETE.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    /** True when a position belongs to the configured indicator ring cuboid. */
    private boolean isInsideConfiguredColorRing(BlockPos pos) {
        if (colorRingPos1 == null || colorRingPos2 == null) return false;
        return pos.getX() >= Math.min(colorRingPos1.getX(), colorRingPos2.getX())
                && pos.getX() <= Math.max(colorRingPos1.getX(), colorRingPos2.getX())
                && pos.getY() >= Math.min(colorRingPos1.getY(), colorRingPos2.getY())
                && pos.getY() <= Math.max(colorRingPos1.getY(), colorRingPos2.getY())
                && pos.getZ() >= Math.min(colorRingPos1.getZ(), colorRingPos2.getZ())
                && pos.getZ() <= Math.max(colorRingPos1.getZ(), colorRingPos2.getZ());
    }

    private static boolean isArenaColorAccent(BlockState state) {
        if (BlockPartyColors.isConcrete(state)) return true;
        Block block = state.getBlock();
        for (DyeColor color : BlockPartyColors.allColors()) {
            if (BlockPartyColors.getStainedGlass(color) == block) return true;
        }
        return false;
    }

    private void updateArenaAccents(DyeColor color) {
        // Xmas is a fixed white/neutral palette: never recolour its stained-glass walls or screen.
        if (level == null || color == null || "xmas".equals(id) || !isGameInProgress()) return;
        for (Map.Entry<BlockPos, BlockState> entry : originalArenaAccentSnapshot.entrySet()) {
            Block original = entry.getValue().getBlock();
            boolean stainedGlass = false;
            for (DyeColor dye : BlockPartyColors.allColors()) {
                if (BlockPartyColors.getStainedGlass(dye) == original) { stainedGlass = true; break; }
            }
            Block replacement = stainedGlass
                    ? BlockPartyColors.getStainedGlass(color) : BlockPartyColors.getConcrete(color);
            level.setBlock(entry.getKey(), replacement.defaultBlockState(), 3);
        }
    }

    private void restoreOriginalArenaAccents() {
        if (level == null) return;
        // Keep the white indicator positions cached between matches. Clearing
        // this snapshot here would make every match after the first unable to
        // recolour the frame, because captureArenaAccents() runs on arena load.
        for (Map.Entry<BlockPos, BlockState> entry : originalArenaAccentSnapshot.entrySet()) {
            level.setBlock(entry.getKey(), Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
        }
        setDjLights(true);
    }

    /** Updates the Xmas screen independently from the other arena variants. */
    private void updateArenaWelcomeDisplay() {
        if (level == null || displayCenter == null) return;
        if ("xmas".equals(id)) {
            refreshXmasArenaScreen();
            return;
        }
        String tag = "bp_target_" + id;
        String headingTag = tag + "_heading";
        AABB area = new AABB(displayCenter.getX() - 64, displayCenter.getY() - 16, displayCenter.getZ() - 8,
                displayCenter.getX() + 64, displayCenter.getY() + 16, displayCenter.getZ() + 12);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(tag) || entity.getTags().contains(headingTag))) old.discard();
        boolean classicTarget = (gameMode == GameMode.CLASSIC || gameMode == GameMode.HARDCORE)
                && (phase == Phase.PREPARE || phase == Phase.FALL) && targetColor != null;
        boolean memoryRevealTarget = gameMode == GameMode.MEMORY
                && phase == Phase.MEMORY_REVEAL && targetColor != null;
        double x = displayCenter.getX() + 0.5 + getTargetDisplayFrontX();
        double y = displayCenter.getY() + 2.2;
        double z = displayCenter.getZ() + 0.5 + getTargetDisplayFrontZ();
        // Keep the coloured BlockParty brand visible while the arena is idle or counting down.
        if (phase == Phase.WAITING || phase == Phase.COUNTDOWN) {
            BlockPartyText.spawnTextDisplay(level, x, y, z, targetDisplayYaw,
                    blockPartyBrand(), 16.0F, headingTag);
            return;
        }
        if (!classicTarget && !memoryRevealTarget) return;
        Component target = getTargetDisplayComponent();
        BlockPartyText.spawnTextDisplay(level, x, y, z, targetDisplayYaw, target, 16.0F, tag);
    }

    /**
     * Xmas-only renderer: centre the text on the white panel, put it one block
     * in front of the panel, and face it toward the dancers. Recreate it if another
     * refresh or chunk/entity reload has removed the Text Display.
     */
    private static Component createRainbowBlockPartyText() {
        return blockPartyBrand();
    }

    private void refreshXmasArenaScreen() {
        if (level == null || pos1 == null || pos2 == null || !"xmas".equals(id)) return;

        boolean showTarget = targetColor != null
                && (((gameMode == GameMode.CLASSIC || gameMode == GameMode.HARDCORE)
                        && (phase == Phase.WAITING_FOR_COLOR || phase == Phase.PREPARE || phase == Phase.FALL))
                || (gameMode == GameMode.MEMORY && phase == Phase.MEMORY_REVEAL));
        String text = showTarget ? getTargetDisplayComponent().getString() : null;
        Component displayText = showTarget ? getTargetDisplayComponent() : null;

        int minX = Math.min(pos1.getX(), pos2.getX());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());
        int floorY = pos1.getY();
        double x = (minX + maxX + 1) / 2.0;
        double y = floorY + 14.5;
        double z = minZ - 1.5;
        String tag = "bp_target_" + id;

        // Find the display by its persistent entity tag and position. Do not depend
        // on lastXmasScreenText: Arena instances can be reconstructed while the
        // Text Display remains saved in the world.
        AABB area = new AABB(minX - 32, level.getMinBuildHeight(), minZ - 32,
                maxX + 32, level.getMaxBuildHeight(), maxZ + 32);
        // Show the fixed BLOCKPARTY heading only while the arena is idle or the
        // lobby countdown is running. Hide it as soon as beginMatch enters
        // TELEPORT_COUNTDOWN, and restore it after endGame returns to WAITING.
        String headingTag = "bp_target_" + id + "_heading";
        boolean showHeading = phase == Phase.WAITING || phase == Phase.COUNTDOWN;
        List<Display.TextDisplay> headings = level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(headingTag));
        if (!showHeading) {
            for (Display.TextDisplay heading : headings) heading.discard();
        } else if (headings.isEmpty()) {
            BlockPartyText.spawnTextDisplay(level, x, y + 1.65, z, 0.0F,
                    createRainbowBlockPartyText(), 16.0F, headingTag);
            xmasHeadingUpdated = true;
        } else {
            // Existing worlds can contain the old rainbow title. Upgrade it once per
            // Arena instance, then leave it alone to avoid per-refresh flicker.
            if (!xmasHeadingUpdated) {
                BlockPartyText.updateTextDisplay(headings.get(0), level, createRainbowBlockPartyText(), 16.0F);
                xmasHeadingUpdated = true;
            }
            for (int i = 1; i < headings.size(); i++) headings.get(i).discard();
        }

        // The rainbow heading is the only idle/ lobby title. Do not create the
        // legacy pink BLOCKPARTY / MEMORY MODE fallback underneath it.
        if (!showTarget) {
            // Remove any previous-version or pre-restart target display. This
            // path runs only on an arena state event, never from a timer.
            for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                    entity -> entity.getTags().contains(tag))) old.discard();
            lastXmasScreenText = null;
            return;
        }

        // Reuse the existing target display. Comparing serialized component JSON is
        // not stable across Minecraft saves/loads and caused this method to discard
        // and respawn the same BLOCKPARTY entity on every refresh.
        List<Display.TextDisplay> existing = level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(tag));
        Display.TextDisplay keeper = null;
        for (Display.TextDisplay display : existing) {
            boolean correctlyPlaced = Math.abs(display.getX() - x) < 0.75
                    && Math.abs(display.getY() - y) < 0.75
                    && Math.abs(display.getZ() - z) < 0.75;
            if (correctlyPlaced && keeper == null) {
                keeper = display;
            } else {
                // Remove misplaced displays and duplicates left by earlier versions.
                display.discard();
            }
        }

        if (keeper != null) {
            // Do absolutely nothing while the announced colour is unchanged.
            // Updating the entity data repeatedly makes the client redraw the text
            // and was the source of the periodic blinking.
            if (!text.equals(lastXmasScreenText)) {
                BlockPartyText.updateTextDisplay(keeper, level, displayText, 16.0F);
                lastXmasScreenText = text;
            }
            return;
        }

        // Yaw 0 faces south (+Z), toward players standing on the dance floor.
        Display.TextDisplay created = BlockPartyText.spawnTextDisplay(level, x, y, z, 0.0F,
                displayText, 16.0F, tag);
        if (created != null && created.isAddedToLevel()) {
            lastXmasScreenText = text;
            BlockPartyMod.LOGGER.info("Xmas arena screen '{}' created at ({}, {}, {}) facing south.",
                    text, x, y, z);
        } else {
            BlockPartyMod.LOGGER.error("Could not add Xmas arena Text Display at ({}, {}, {}).", x, y, z);
        }
    }

    private void updateColorDisplay() {
        if (level == null) return;
        if ("xmas".equals(id)) {
            refreshXmasArenaScreen();
            return;
        }
        // Use the schematic generator's persisted white-board anchor and facing.
        // Do not derive a new position from the floor bounds; that places the text
        // between the board and adjacent blocks on the Xmas variant.
        if (targetColor == null) return;
        if (displayCenter == null && pos1 != null && pos2 != null) {
            if (!customDisplayPosition) {
                int centerX = Math.min(pos1.getX(), pos2.getX()) + (Math.abs(pos2.getX() - pos1.getX()) + 1) / 2;
                int floorY = pos1.getY();
                int northWallZ = Math.min(pos1.getZ(), pos2.getZ()) - 9;
                displayCenter = new BlockPos(centerX, floorY + 11, northWallZ);
                targetDisplayYaw = 0.0F;
            }
        }
        if (displayCenter == null) return;
        String tag = "bp_target_" + id;
        AABB area = new AABB(displayCenter.getX() - 64, displayCenter.getY() - 16, displayCenter.getZ() - 8,
                displayCenter.getX() + 64, displayCenter.getY() + 16, displayCenter.getZ() + 12);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                entity -> entity.getTags().contains(tag))) old.discard();

        if ("inni_hodet_ditt".equals(selectedMusicTrackId)) {
            int frame = Math.floorMod(specialScreenTicks, 140) / 20;
            String lyric = switch (frame) {
                case 0 -> "INNI";
                case 2 -> "HODET";
                case 4 -> "DITT!";
                default -> "";
            };
            if (!lyric.isEmpty()) {
                BlockPartyText.spawnTextDisplay(level, displayCenter.getX() + 0.5 + getTargetDisplayFrontX(),
                        displayCenter.getY() - 0.3, displayCenter.getZ() + 0.5 + getTargetDisplayFrontZ(), targetDisplayYaw,
                        Component.literal(lyric).withStyle(ChatFormatting.WHITE),
                        12.0F, tag);
            }
            return;
        }

        ChatFormatting textColor = switch (targetColor) {
            case WHITE, LIGHT_GRAY, YELLOW, LIME -> ChatFormatting.WHITE;
            case ORANGE, BROWN -> ChatFormatting.GOLD;
            case MAGENTA, PINK, PURPLE -> ChatFormatting.LIGHT_PURPLE;
            case LIGHT_BLUE, CYAN -> ChatFormatting.AQUA;
            case GRAY, BLACK -> ChatFormatting.WHITE;
            case BLUE -> ChatFormatting.BLUE;
            case GREEN -> ChatFormatting.GREEN;
            case RED -> ChatFormatting.RED;
        };
        Component text = getTargetDisplayComponent();
        // Use exactly the same visible centre as the welcome title. The previous
        // lower anchor put target text behind the main arena's panel, leaving only
        // the old "BlockParty" title visible during Memory Mode.
        BlockPartyText.spawnTextDisplay(level, displayCenter.getX() + 0.5 + getTargetDisplayFrontX(),
                displayCenter.getY() + 2.2, displayCenter.getZ() + 0.5 + getTargetDisplayFrontZ(),
                targetDisplayYaw, text, 16.0F, tag);
    }

    public boolean handleBeaconInteraction(ServerPlayer player, BlockPos clickedPos) {
        if (!activeBeacons.containsKey(clickedPos) || phase != Phase.PREPARE) return false;
        if (!players.contains(player.getUUID()) || !alive.contains(player.getUUID())) return false;

        BlockState restore = activeBeacons.remove(clickedPos);
        level.setBlock(clickedPos, restore == null ? Blocks.AIR.defaultBlockState() : restore, 3);
        int powerRoll = random.nextInt(100);
        PowerUp powerUp = powerRoll < 2 ? PowerUp.FREEZE
                : powerRoll < 4 ? PowerUp.TNT
                : powerRoll < 7 ? PowerUp.SLOWNESS
                : powerRoll < 17 ? PowerUp.LEAP
                : powerRoll < 27 ? PowerUp.COLOR_TELEPORTER
                : powerRoll < 37 ? PowerUp.COLOR_SCANNER
                : powerRoll < 47 ? PowerUp.LUCKY_LANDING
                : powerRoll < 57 ? PowerUp.SPEED_UPGRADE
                : powerRoll < 67 ? PowerUp.SUPER_JUMP
                : powerRoll < 75 ? PowerUp.NIGHT_VISION
                : powerRoll < 81 ? PowerUp.COTTON_PICKER
                : powerRoll < 89 ? PowerUp.COLOR_RAIN
                : powerRoll < 92 ? PowerUp.BLACKOUT
                : powerRoll < 95 ? PowerUp.FAKE_COLOR
                : powerRoll < 98 ? PowerUp.PUMPKIN_VISION : powerRoll < 99 ? PowerUp.PANIC_MODE : PowerUp.FULL_SOM_FAEN;
        Holder<MobEffect> effect = null;
        int amplifier = 0;
        String label;
        switch (powerUp) {
            case SPEED_UPGRADE -> { effect = MobEffects.MOVEMENT_SPEED; amplifier = 2; label = "SPEED UPGRADE"; }
            case NIGHT_VISION -> { effect = MobEffects.NIGHT_VISION; label = "NIGHT VISION"; }
            case SUPER_JUMP -> { effect = MobEffects.JUMP; amplifier = 3; label = "SUPER JUMP"; }
            case SLOWNESS -> { effect = MobEffects.MOVEMENT_SLOWDOWN; amplifier = 1; label = "SLOWNESS TRAP"; }
            case LEAP -> label = "LEAP";
            case COLOR_TELEPORTER -> label = "COLOR TELEPORTER";
            case COLOR_SCANNER -> label = "COLOR SCANNER";
            case LUCKY_LANDING -> label = "LUCKY LANDING";
            case COLOR_RAIN -> label = "COLOR RAIN";
            case COTTON_PICKER -> label = "COTTON PICKER";
            case BLACKOUT -> { effect = MobEffects.DARKNESS; label = "BLACKOUT"; }
            case FAKE_COLOR -> label = "FAKE COLOR";
            case PUMPKIN_VISION -> label = "PUMPKIN VISION";
            case PANIC_MODE -> label = "PANIC MODE";
            case FULL_SOM_FAEN -> { effect = MobEffects.CONFUSION; label = "FULL SOM FAEN!"; }
            case FREEZE -> label = "FREEZE";
            case TNT -> label = "TNT";
            default -> throw new IllegalStateException("Unknown power-up");
        }

        boolean activated = true;
        UUID uuid = player.getUUID();
        if (powerUp == PowerUp.FREEZE) {
            frozenPlayers.put(uuid, new FreezeState(player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot(), 40));
            player.setDeltaMovement(0.0D, 0.0D, 0.0D);
            sendSystemMessage(player, Component.literal("FREEZE! Du er låst fast i 2 sekunder.")
                    .withStyle(ChatFormatting.AQUA));
        } else if (powerUp == PowerUp.TNT) {
            // TNT launches the player sharply upward, making the landing and next
            // target-color positioning much harder without dealing direct damage.
            double blastX = (random.nextDouble() - 0.5D) * 0.36D;
            double blastZ = (random.nextDouble() - 0.5D) * 0.36D;
            player.setDeltaMovement(blastX, 1.85D, blastZ);
            player.hurtMarked = true;
            player.fallDistance = 0.0F;
            level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2D,
                    player.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
            player.playNotifySound(SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
            sendSystemMessage(player, Component.literal("TNT! BOOM! Du ble sendt til himmels!")
                    .withStyle(ChatFormatting.RED));
        } else if (powerUp == PowerUp.LEAP) {
            ItemStack feather = new ItemStack(Items.FEATHER);
            feather.set(DataComponents.CUSTOM_NAME, Component.literal("LEAP BOOST")
                    .withStyle(ChatFormatting.GREEN));
            feather.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            if (!player.getInventory().getItem(0).isEmpty()) {
                activated = false;
                sendSystemMessage(player, Component.literal("Slot 1 er opptatt. Frigjør plassen for LEAP BOOST.")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                player.getInventory().setItem(0, feather);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                sendSystemMessage(player, Component.literal("LEAP BOOST-fjæren er lagt i slot 1.")
                        .withStyle(ChatFormatting.GREEN));
            }
        } else if (powerUp == PowerUp.COLOR_TELEPORTER) {
            List<BlockPos> safeTiles = new ArrayList<>();
            for (Map.Entry<BlockPos, BlockState> entry : floorSnapshot.entrySet()) {
                if (BlockPartyColors.getColor(entry.getValue()) != targetColor) continue;
                BlockPos tile = entry.getKey();
                // Arena lighting uses invisible LIGHT blocks one block above the floor.
                // They have no collision and are safe to stand inside, so only reject
                // blocks that actually have a collision shape in the player's space.
                BlockPos feetPos = tile.above();
                BlockPos headPos = tile.above(2);
                if (!level.getBlockState(feetPos).getCollisionShape(level, feetPos).isEmpty()
                        || !level.getBlockState(headPos).getCollisionShape(level, headPos).isEmpty()) continue;
                boolean occupied = false;
                for (UUID otherId : alive) {
                    if (otherId.equals(uuid)) continue;
                    ServerPlayer other = level.getServer().getPlayerList().getPlayer(otherId);
                    if (other != null && other.blockPosition().closerThan(tile.above(), 1.5D)) {
                        occupied = true;
                        break;
                    }
                }
                if (!occupied) safeTiles.add(tile);
            }
            if (safeTiles.isEmpty()) {
                activated = false;
                sendSystemMessage(player, Component.literal("COLOR TELEPORTER fant ingen ledig trygg blokk i målfargen.")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                BlockPos destination = safeTiles.get(random.nextInt(safeTiles.size()));
                player.teleportTo(level, destination.getX() + 0.5D, destination.getY() + 1.05D,
                        destination.getZ() + 0.5D, player.getYRot(), player.getXRot());
            }
        } else if (powerUp == PowerUp.COLOR_RAIN) {
            // Picking it up only schedules the effect; the current floor remains untouched.
            colorRainCharges = Math.min(3, colorRainCharges + 1);
            sendSystemMessage(player, Component.literal(
                    "COLOR RAIN aktivert! Fargede betongblokker regner ned på dansegulvet neste runde.")
                    .withStyle(ChatFormatting.GREEN));
        } else if (powerUp == PowerUp.COTTON_PICKER) {
            cottonPickerPlayers.add(uuid);
            applyCottonPickerView(player);
            sendSystemMessage(player, Component.literal("COTTON PICKER! Hele dansegulvet ser ut som hvit ull for deg denne runden!")
                    .withStyle(ChatFormatting.RED));
        } else if (powerUp == PowerUp.COLOR_SCANNER) {
            scannerTicks.put(uuid, 60);
        } else if (powerUp == PowerUp.LUCKY_LANDING) {
            luckyLanding.add(uuid);
        } else if (powerUp == PowerUp.FAKE_COLOR) {
            List<DyeColor> decoys = palette.stream().filter(color -> color != targetColor).toList();
            if (decoys.isEmpty()) {
                activated = false;
                sendSystemMessage(player, Component.literal("FAKE COLOR kunne ikke finne en annen gulvfarge.")
                        .withStyle(ChatFormatting.YELLOW));
            } else {
                DyeColor fakeColor = decoys.get(random.nextInt(decoys.size()));
                fakeDisplayedColors.put(uuid, fakeColor);
                setTargetColorItem(player, fakeColor);
                sendSystemMessage(player, Component.literal("FAKE COLOR! Hotbar-blokken viser feil farge.")
                        .withStyle(ChatFormatting.RED));
            }
        } else if (powerUp == PowerUp.PUMPKIN_VISION) {
            ItemStack pumpkinHelmet = new ItemStack(Items.CARVED_PUMPKIN);
            pumpkinHelmet.set(DataComponents.CUSTOM_NAME, Component.literal("PUMPKIN VISION")
                    .withStyle(ChatFormatting.YELLOW));
            pumpkinHelmet.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            player.getInventory().armor.set(3, pumpkinHelmet);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            pumpkinVisionPlayers.add(uuid);
            pumpkinVisionExpiryTicks.put(uuid, level.getGameTime() + 20L * 10L);
        } else if (powerUp == PowerUp.PANIC_MODE) {
            panicModePlayers.add(uuid);
            PacketDistributor.sendToPlayer(player, new PowerUpVisualPayload(
                    PowerUpVisualPayload.START_CAMERA_SHAKE, 80));
        } else if (powerUp == PowerUp.FULL_SOM_FAEN) {
            // Use Minecraft's native Nausea renderer for the characteristic rotating view.
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 20 * 12, 0, false, true, true));
            roundPowerupEffects.computeIfAbsent(uuid, ignored -> new HashSet<>()).add(MobEffects.CONFUSION);
        } else if (player.hasEffect(effect)) {
            activated = false;
            sendSystemMessage(player, Component.literal("Du har allerede denne effekten. Beaconen er brukt opp.")
                    .withStyle(ChatFormatting.YELLOW));
        } else {
            int durationTicks = powerUp == PowerUp.NIGHT_VISION ? 20 * 10
                    : powerUp == PowerUp.BLACKOUT ? 20 * 10 : 20 * 60;
            player.addEffect(new MobEffectInstance(effect, durationTicks, amplifier, false, true, true));
            roundPowerupEffects.computeIfAbsent(uuid, ignored -> new HashSet<>()).add(effect);
            if (powerUp == PowerUp.SPEED_UPGRADE || powerUp == PowerUp.SUPER_JUMP) {
                extendedPowerupExpiryRounds.computeIfAbsent(uuid, ignored -> new HashMap<>())
                        .put(effect, round + 1);
            }
        }

        if (activated) {
            powerupsCollected.merge(uuid, 1, Integer::sum);
            AchievementManager.record(player, "powerups", 1);
            AchievementManager.record(player, "powerup:" + powerUp.name(), 1);
            DailyChallengeManager.recordPowerup(level.getServer(), player);
            boolean penalty = switch (powerUp) {
                case SLOWNESS, COTTON_PICKER, BLACKOUT, FAKE_COLOR, PUMPKIN_VISION, PANIC_MODE, FULL_SOM_FAEN, FREEZE -> true;
                default -> false;
            };
            // Announce every pickup with the player's permanent rank colour.
            PlayerStatsManager.Rank playerRank = PlayerStatsManager.getRank(
                    PlayerStatsManager.getRecord(uuid).points());
            Component pickupAnnouncement = Component.literal(player.getName().getString())
                    .withStyle(PlayerStatsManager.getRankColor(playerRank))
                    .append(Component.literal(" plukket opp en ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(label + "!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
            broadcast(pickupAnnouncement);
        }
        if (activated) {
            level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, false,
                    player.getX(), player.getY() + 1.0D, player.getZ(), 10, 0.28D, 0.35D, 0.28D, 0.02D);
            level.sendParticles(player, ParticleTypes.END_ROD, false,
                    player.getX(), player.getY() + 1.1D, player.getZ(), 5, 0.22D, 0.28D, 0.22D, 0.015D);
            playSound(ModSounds.POWERUP_PICKUP, SoundSource.PLAYERS, 0.75F, 1.12F);
        }
        updateScoreboard(level.getServer());
        return true;
    }

    public static boolean isLeapFeather(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.FEATHER)) return false;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && "LEAP BOOST".equals(name.getString());
    }

    /** Reserved slot-9 projectile power-up; ordinary snowballs never unlock BlockParty hotbar scrolling. */
    public static boolean isKnockbackSnowball(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.SNOWBALL)) return false;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && "KNOCKBACK SNOWBALL".equals(name.getString());
    }

    private static boolean isPumpkinVisionHelmet(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.CARVED_PUMPKIN)) return false;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && "PUMPKIN VISION".equals(name.getString());
    }

    /** Right-click activation for the bankable LEAP BOOST item. */
    public boolean handlePowerupItemInteraction(ServerPlayer player, ItemStack stack) {
        if (phase != Phase.PREPARE || !alive.contains(player.getUUID()) || !isLeapFeather(stack)) return false;
        var look = player.getLookAngle();
        var motion = player.getDeltaMovement();
        double horizontalLength = Math.sqrt(look.x * look.x + look.z * look.z);
        double forwardX = horizontalLength > 0.001D ? look.x / horizontalLength : 0.0D;
        double forwardZ = horizontalLength > 0.001D ? look.z / horizontalLength : 0.0D;
        player.setDeltaMovement(motion.x + forwardX * 0.7D, Math.max(0.95D, motion.y + 0.65D),
                motion.z + forwardZ * 0.7D);
        player.hurtMarked = true;
        leapFallProtection.add(player.getUUID());
        AchievementManager.record(player, "powerup:LEAP", 1);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        player.getInventory().setChanged();
        player.getInventory().selected = TARGET_BLOCK_SLOT;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(TARGET_BLOCK_SLOT));
        sendSystemMessage(player, Component.literal("LEAP BOOST aktivert!").withStyle(ChatFormatting.GREEN));
        player.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8F, 1.35F);
        return true;
    }

    private void spawnPowerUpBeacons(int requested) {
        // First wave is possible in round 2. Spawn every other round while there
        // are available floor tiles; power-up availability must not depend on RNG.
        if (level == null || floorSnapshot.isEmpty() || !activeBeacons.isEmpty() || round < 2) return;
        int roundsSinceLastSpawn = round - lastPowerupRound;
        if (activeBeacons.size() >= 5 || roundsSinceLastSpawn < 2) return;
        boolean guaranteedSpawn = true;
        List<BlockPos> candidates = new ArrayList<>(floorSnapshot.keySet());
        Collections.shuffle(candidates, random);
        List<BlockPos> chosenFloors = new ArrayList<>();
        for (BlockPos candidate : candidates) {
            if (!BlockPartyColors.isConcrete(level.getBlockState(candidate))) continue;
            boolean occupied = false;
            for (UUID uuid : alive) {
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
                if (player != null && player.blockPosition().getX() == candidate.getX()
                        && player.blockPosition().getZ() == candidate.getZ()) { occupied = true; break; }
            }
            if (occupied) continue;
            boolean tooClose = false;
            int minimumSpacing = guaranteedSpawn ? 8 : 15;
            for (BlockPos other : chosenFloors) {
                if (other.distSqr(candidate) < (double) minimumSpacing * minimumSpacing) {
                    tooClose = true;
                    break;
                }
            }
            if (tooClose) continue;
            BlockPos beaconPos = candidate.above();
            BlockState existingBeaconSpace = level.getBlockState(beaconPos);
            // Invisible light blocks are intentionally placed one block above the
            // dance floor for arena lighting. Treat them as valid beacon locations;
            // activeBeacons stores the original state so removeActiveBeacon restores
            // the light block after the power-up is collected or the round ends.
            if (!existingBeaconSpace.isAir() && !existingBeaconSpace.is(Blocks.LIGHT)) continue;
            chosenFloors.add(candidate.immutable());
            activeBeacons.put(beaconPos.immutable(), existingBeaconSpace);
            level.setBlock(beaconPos, Blocks.BEACON.defaultBlockState(), 3);
            if (chosenFloors.size() >= requested) break;
        }
        if (!chosenFloors.isEmpty()) {
            lastPowerupRound = round;
            broadcast(Component.literal(chosenFloors.size() + " Power-Ups har spawnet. Finn dem!")
                    .withStyle(ChatFormatting.GREEN));
            playSound(ModSounds.BEACON_SPAWN, SoundSource.PLAYERS, 0.65F, 1.0F);
        }
    }

    private void removeActiveBeacon() {
        if (level == null || activeBeacons.isEmpty()) return;
        for (Map.Entry<BlockPos, BlockState> entry : new HashMap<>(activeBeacons).entrySet()) {
            level.setBlock(entry.getKey(), entry.getValue() == null ? Blocks.AIR.defaultBlockState() : entry.getValue(), 3);
        }
        activeBeacons.clear();
    }

    /** Send fake white-wool block updates only to the player who collected Cotton Picker. */
    private void applyCottonPickerView(ServerPlayer player) {
        if (level == null || !player.serverLevel().dimension().equals(level.dimension())) return;
        BlockState cotton = Blocks.WHITE_WOOL.defaultBlockState();
        for (BlockPos pos : floorSnapshot.keySet()) {
            player.connection.send(new ClientboundBlockUpdatePacket(pos, cotton));
        }
    }

    /** Restore the real current floor states for this player without changing the server world. */
    private void restoreCottonPickerView(ServerPlayer player) {
        if (!cottonPickerPlayers.remove(player.getUUID())) return;
        if (level == null || !player.serverLevel().dimension().equals(level.dimension())) return;
        for (BlockPos pos : floorSnapshot.keySet()) {
            player.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        }
    }

    private void tickPumpkinVision(MinecraftServer server) {
        if (pumpkinVisionExpiryTicks.isEmpty() || level == null) return;
        long now = level.getGameTime();
        for (Map.Entry<UUID, Long> entry : new HashMap<>(pumpkinVisionExpiryTicks).entrySet()) {
            if (now < entry.getValue()) continue;
            UUID uuid = entry.getKey();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && isPumpkinVisionHelmet(player.getInventory().armor.get(3))) {
                player.getInventory().armor.set(3, ItemStack.EMPTY);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.45F, 1.6F);
            }
            pumpkinVisionExpiryTicks.remove(uuid);
            pumpkinVisionPlayers.remove(uuid);
        }
    }

    private void clearActivePowerUps(MinecraftServer server) {
        // Restore each affected player's private Cotton Picker floor view.
        for (UUID uuid : new HashSet<>(cottonPickerPlayers)) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) restoreCottonPickerView(player);
            else cottonPickerPlayers.remove(uuid);
        }

        // Normal effects end with the round. SPEED UPGRADE and SUPER JUMP are
        // deliberately retained until the end of the following round.
        for (Map.Entry<UUID, Set<Holder<MobEffect>>> entry : new HashMap<>(roundPowerupEffects).entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) continue;
            Map<Holder<MobEffect>, Integer> expiry = extendedPowerupExpiryRounds.getOrDefault(
                    entry.getKey(), Map.of());
            for (Holder<MobEffect> effect : entry.getValue()) {
                boolean keepForFollowingRound = expiry.containsKey(effect)
                        && round < expiry.get(effect);
                if (!keepForFollowingRound && !effect.equals(MobEffects.NIGHT_VISION)
                        && !effect.equals(MobEffects.CONFUSION) && !effect.equals(MobEffects.DARKNESS)) {
                    player.removeEffect(effect);
                }
            }
        }
        // Blackout effects keep their full ten-second duration and expire naturally.
        roundPowerupEffects.clear();

        // Remove carried effects once their promised extra round has finished.
        for (Map.Entry<UUID, Map<Holder<MobEffect>, Integer>> entry
                : new HashMap<>(extendedPowerupExpiryRounds).entrySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            var iterator = entry.getValue().entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Holder<MobEffect>, Integer> carried = iterator.next();
                if (round >= carried.getValue()) {
                    if (player != null) player.removeEffect(carried.getKey());
                    iterator.remove();
                }
            }
            if (entry.getValue().isEmpty()) extendedPowerupExpiryRounds.remove(entry.getKey());
        }

        // Restore the real target-colour item after Fake Color has expired.
        for (UUID uuid : new HashSet<>(fakeDisplayedColors.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && alive.contains(uuid) && targetColor != null) {
                setTargetColorItem(player, targetColor);
            }
        }
        fakeDisplayedColors.clear();

        // PUMPKIN VISION is timed independently and remains active for its full 10 seconds.
        // Panic Mode is round-scoped and is cleared here.
        for (UUID uuid : new HashSet<>(panicModePlayers)) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) {
                PacketDistributor.sendToPlayer(player, new PowerUpVisualPayload(
                        PowerUpVisualPayload.CLEAR_CAMERA_SHAKE, 0));
            }
        }
        panicModePlayers.clear();

        scannerTicks.clear();
        leapFallProtection.clear();
        // Freeze runs on its own timer and is not cancelled by unrelated pickups.
        // Lucky Landing is intentionally retained until the FALL phase resolves.
        // LEAP BOOST feathers intentionally remain in inventory for a later round.
    }

    /** Clears every active or banked power-up when one player leaves or is eliminated. */
    private void clearPlayerRoundPowerUps(ServerPlayer player) {
        UUID uuid = player.getUUID();
        PacketDistributor.sendToPlayer(player, new BlockPartyHudPayload(false));
        restoreCottonPickerView(player);

        Set<Holder<MobEffect>> effects = roundPowerupEffects.remove(uuid);
        if (effects != null) for (Holder<MobEffect> effect : effects) player.removeEffect(effect);
        Map<Holder<MobEffect>, Integer> carried = extendedPowerupExpiryRounds.remove(uuid);
        if (carried != null) for (Holder<MobEffect> effect : carried.keySet()) player.removeEffect(effect);

        fakeDisplayedColors.remove(uuid);
        pumpkinVisionExpiryTicks.remove(uuid);
        if (pumpkinVisionPlayers.remove(uuid)
                && isPumpkinVisionHelmet(player.getInventory().armor.get(3))) {
            player.getInventory().armor.set(3, ItemStack.EMPTY);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
        if (panicModePlayers.remove(uuid)) {
            PacketDistributor.sendToPlayer(player, new PowerUpVisualPayload(
                    PowerUpVisualPayload.CLEAR_CAMERA_SHAKE, 0));
        }
        scannerTicks.remove(uuid);
        luckyLanding.remove(uuid);
        frozenPlayers.remove(uuid);
        leapFallProtection.remove(uuid);
    }

    /** Remove any banked LEAP BOOST items only when the match is completely over. */
    private void clearLeapFeathers(MinecraftServer server) {
        for (UUID uuid : players) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) continue;
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                if (isLeapFeather(player.getInventory().getItem(slot))) {
                    player.getInventory().setItem(slot, ItemStack.EMPTY);
                }
            }
            player.inventoryMenu.broadcastChanges();
        }
    }

    private void playSound(Holder<SoundEvent> sound, SoundSource source, float volume, float pitch) {
        if (level == null) return;
        for (UUID uuid : players) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) {
                player.connection.send(new ClientboundSoundPacket(sound, source, player.getX(), player.getY(), player.getZ(), volume, pitch, random.nextLong()));
            }
        }
    }

    /** Play the floor-reveal cue only for players who are still alive in the match. */
    private void playSoundToAlive(Holder<SoundEvent> sound, float volume, float pitch) {
        if (level == null) return;
        for (UUID uuid : alive) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) {
                player.connection.send(new ClientboundSoundPacket(sound, SoundSource.PLAYERS,
                        player.getX(), player.getY(), player.getZ(), volume, pitch, random.nextLong()));
            }
        }
    }

    private String selectWinningSong() {
        List<Track> tracks = MusicTrackManager.getTracks(id);
        selectedMusicWasRandom = false;
        if (tracks.isEmpty()) return null;
        Map<String, Integer> counts = new HashMap<>();
        Set<String> enabledIds = new HashSet<>();
        for (Track track : tracks) enabledIds.add(track.id());
        for (String vote : musicVotes.values()) {
            if (RANDOM_MUSIC_VOTE.equals(vote) || enabledIds.contains(vote)) counts.merge(vote, 1, Integer::sum);
        }
        if (counts.isEmpty()) {
            selectedMusicWasRandom = true;
            return tracks.get(random.nextInt(tracks.size())).id();
        }
        int max = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<String> winners = counts.entrySet().stream().filter(entry -> entry.getValue() == max)
                .map(Map.Entry::getKey).toList();
        String winner = winners.get(random.nextInt(winners.size()));
        if (RANDOM_MUSIC_VOTE.equals(winner)) {
            selectedMusicWasRandom = true;
            return tracks.get(random.nextInt(tracks.size())).id();
        }
        return winner;
    }

    /** Preloads the selected track during the five-second teleport countdown. */
    private void scheduleMusicForMatchStart() {
        Track track = selectedMusicTrackId == null ? null : MusicTrackManager.get(id, selectedMusicTrackId);
        if (track == null) return;
        stopMusic();
        long sharedStartAt = System.currentTimeMillis() + TELEPORT_COUNTDOWN_TICKS * 50L;
        scheduleTrackPlayback(track, sharedStartAt);
        BlockPartyMod.LOGGER.info("Preloading BlockParty track '{}' for shared match start at {}.",
                track.name(), sharedStartAt);
    }

    /** Sends one exact future start instant to both the Live Worker and Minecraft clients. */
    private void scheduleTrackPlayback(Track track, long sharedStartAt) {
        if (track == null) return;
        activeMusicId = track.soundId();
        musicTicksRemaining = track.durationTicks();
        musicFinished = false;
        musicPaused = false;
        musicStartDelayTicks = 0;
        musicScheduledStartAtEpochMillis = sharedStartAt;
        LiveMusicSync.play(id, track, sharedStartAt);
        sendMusicControl(MusicControlPayload.PLAY, sharedStartAt);
    }

    private void playSelectedMusic() {
        stopMusic();
        Track track = selectedMusicTrackId == null ? null : MusicTrackManager.get(id, selectedMusicTrackId);
        if (track == null) return;
        // Fallback starts use a short shared lead so the Worker never applies its
        // six-second default preparation delay when the selected track starts late.
        long sharedStartAt = System.currentTimeMillis() + 750L;
        scheduleTrackPlayback(track, sharedStartAt);
        BlockPartyMod.LOGGER.info("Starting client-controlled BlockParty track '{}' ({}) for {} player(s).",
                track.name(), track.soundId(), players.size());
    }

    /** Start Dåseduft as soon as players arrive; its vocal count-in replaces the five-second timer. */
    private void startDaseduftTeleportCountIn() {
        Track track = MusicTrackManager.get(id, "daseduft_i_luften");
        if (track == null) return;
        stopMusic();
        daseduftCountdownElapsedTicks = 0;
        long sharedStartAt = System.currentTimeMillis() + 500L;
        scheduleTrackPlayback(track, sharedStartAt);
        BlockPartyMod.LOGGER.info("Preloading '{}' for its shared spoken 1-2-3 count-in at {}.",
                track.name(), sharedStartAt);
    }

    /** Display 1, 2 and 3 at the measured spoken syllable onsets in Dåseduft. */
    private void tickDaseduftCountIn() {
        if (musicScheduledStartAtEpochMillis > 0L
                && System.currentTimeMillis() < musicScheduledStartAtEpochMillis) return;
        daseduftCountdownElapsedTicks++;
        int shownNumber = daseduftCountdownElapsedTicks == 4 ? 1
                : daseduftCountdownElapsedTicks == 15 ? 2
                : daseduftCountdownElapsedTicks == 26 ? 3 : 0;
        if (shownNumber == 0) return;
        for (UUID uuid : alive) {
            ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(uuid);
            if (viewer == null) continue;
            viewer.connection.send(new ClientboundSetTitlesAnimationPacket(0, 9, 1));
            viewer.connection.send(new ClientboundSetTitleTextPacket(
                    Component.literal(Integer.toString(shownNumber)).withStyle(ChatFormatting.GREEN)));
            viewer.connection.send(new ClientboundSetSubtitleTextPacket(Component.empty()));
        }
        broadcastActionBar(Component.literal("NEDTELLING  " + shownNumber).withStyle(ChatFormatting.GREEN));
    }

    /** Pause the actual client audio channel; its OpenAL playback cursor is retained. */
    private void pauseMusic() {
        if (activeMusicId == null || musicPaused) return;
        musicPaused = true;
        LiveMusicSync.pause(id);
        sendMusicControl(MusicControlPayload.PAUSE);
    }

    /** Resume the same client sound instance from the exact sample where it was paused. */
    private void resumeMusic() {
        if (activeMusicId == null || !musicPaused) return;
        musicPaused = false;
        LiveMusicSync.resume(id);
        sendMusicControl(MusicControlPayload.RESUME);
    }

    private void stopMusic() {
        if (activeMusicId != null) {
            LiveMusicSync.stop(id);
            sendMusicControl(MusicControlPayload.STOP);
        }
        activeMusicId = null;
        musicTicksRemaining = 0;
        musicStartDelayTicks = 0;
        musicScheduledStartAtEpochMillis = 0L;
        daseduftCountdownElapsedTicks = 0;
        musicPaused = false;
    }

    private void sendMusicControl(ServerPlayer player, ResourceLocation soundId, int action) {
        if (player == null) return;
        PacketDistributor.sendToPlayer(player, new MusicControlPayload(soundId, action));
    }

    private void sendMusicControl(int action) {
        sendMusicControl(action, 0L);
    }

    private void sendMusicControl(int action, long startAtEpochMillis) {
        if (level == null) return;
        ResourceLocation id = activeMusicId != null ? activeMusicId
                : ResourceLocation.fromNamespaceAndPath(BlockPartyMod.MOD_ID, "music_control");
        MusicControlPayload payload = new MusicControlPayload(id, action, startAtEpochMillis);
        for (UUID uuid : players) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** Lobby utility items are bound to the player and cannot be dropped or duplicated. */
    public static boolean isProtectedLobbyItem(ItemStack stack) {
        return isMusicVotingBook(stack) || isJoinGameItem(stack) || isLeaveLobbyItem(stack) || isHubItem(stack)
                || isAchievementItem(stack) || isTargetColorBlock(stack) || isLeapFeather(stack);
    }

    private static Component simpleLobbyItemName(String name, ChatFormatting color) {
        return Component.literal(name).withStyle(style -> style.withColor(color).withBold(false).withItalic(false));
    }

    public static boolean isAchievementItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) return false;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && "Achievements".equals(name.getString());
    }

    private ItemStack createAchievementItem() {
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.set(DataComponents.CUSTOM_NAME, simpleLobbyItemName("Achievements", ChatFormatting.LIGHT_PURPLE));
        return book;
    }

    public static boolean isMusicVotingBook(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.MAGMA_CREAM)) return false;
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        return customName != null && ("BlockParty Music Vote".equals(customName.getString())
                || "Vote".equals(customName.getString()) || "Stem på en sang!".equals(customName.getString()));
    }

    /** The lobby play token is an ordinary nether star with a unique custom name. */
    public static boolean isJoinGameItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.NETHER_STAR)) return false;
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        return customName != null && ("BlockParty Join Game".equals(customName.getString())
                || "Join game".equals(customName.getString()));
    }

    public static boolean isHubItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.COMPASS)) return false;
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        return customName != null && ("BlockParty HUB".equals(customName.getString())
                || "Menu".equals(customName.getString()));
    }

    private ItemStack createHubItem() {
        ItemStack compass = new ItemStack(Items.COMPASS);
        compass.set(DataComponents.CUSTOM_NAME, simpleLobbyItemName("Menu", ChatFormatting.YELLOW));
        return compass;
    }

    /** Redstone dust in hotbar slot 9 returns a lobby participant to their saved survival location. */
    public static boolean isLeaveLobbyItem(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.SLIME_BALL)) return false;
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        return customName != null && ("BlockParty Leave Lobby".equals(customName.getString())
                || "Leave lobby".equals(customName.getString()) || "Forlat BlockParty".equals(customName.getString()));
    }

    /** True when a player is anywhere on this map's configured lobby/spectator platform. */
    public boolean isInsideLobbyArea(ServerPlayer player) {
        return player != null && lobbySet && protectsLocation(
                player.serverLevel(), player.getX(), player.getY(), player.getZ());
    }

    /** True while the player is inside the configured map footprint and lobby controls are open. */
    public boolean isLobbyAccessibleTo(ServerPlayer player) {
        if (!lobbySet || player == null) return false;
        // Keep controls unavailable once the match has started, but allow the full
        // configured arena footprint (including the purple/pink spectator platform).
        if (phase != Phase.WAITING && phase != Phase.COUNTDOWN) return false;
        return protectsLocation(player.serverLevel(), player.getX(), player.getY(), player.getZ());
    }

    /** Keep the lobby in Adventure mode with a locked, deterministic control hotbar. */
    public void ensureLobbyItems(ServerPlayer player) {
        if (!lobbySet || level == null || player.serverLevel() != level) return;
        if (phase != Phase.WAITING && phase != Phase.COUNTDOWN) return;
        // Builders keep their creative inventory while outside a joined lobby session.
        // Once they explicitly join, they receive the same fixed lobby controls as everyone else.
        UUID uuid = player.getUUID();
        if (!returnLocations.containsKey(uuid)) return;

        boolean changed = false;
        if (player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) {
            player.setGameMode(GameType.ADVENTURE);
        }

        // Preserve the existing control stacks when possible, but never trust their
        // client-reported slot positions: restore one copy to each fixed slot.
        ItemStack join = findLobbyControlCopy(player, Arena::isJoinGameItem, createJoinGameItem());
        ItemStack leave = findLobbyControlCopy(player, Arena::isLeaveLobbyItem, createLeaveLobbyItem());
        boolean enrolled = players.contains(uuid);
        // The exit control is available to every player who entered the lobby session,
        // even before they enroll with the Nether Star. This lets visitors leave directly.
        boolean showLeave = !podiumFreezeTicks.containsKey(uuid);
        boolean showVote = enrolled && musicVotingUnlocked.contains(uuid);
        ItemStack vote = showVote
                ? findLobbyControlCopy(player, Arena::isMusicVotingBook, createMusicVotingBook())
                : ItemStack.EMPTY;
        ItemStack achievements = enrolled
                ? findLobbyControlCopy(player, Arena::isAchievementItem, createAchievementItem())
                : ItemStack.EMPTY;

        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack desired = switch (slot) {
                case 0 -> vote;
                case 4 -> enrolled ? ItemStack.EMPTY : join;
                case 6 -> achievements;
                case 8 -> showLeave ? leave : ItemStack.EMPTY; // Hotbar slot 9: always available in the lobby session.
                default -> ItemStack.EMPTY;
            };
            ItemStack current = player.getInventory().getItem(slot);
            if (!ItemStack.matches(current, desired)) {
                player.getInventory().setItem(slot, desired.copy());
                changed = true;
            }
        }

        // A stack dragged onto the cursor is still part of the lobby inventory and
        // must not be transferable into another container or dropped outside.
        if (!player.containerMenu.getCarried().isEmpty()) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
        }
        fullLobbyInventoryNotices.remove(uuid);
    }

    private ItemStack findLobbyControlCopy(ServerPlayer player,
                                           java.util.function.Predicate<ItemStack> matcher,
                                           ItemStack fallback) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (matcher.test(stack)) return stack.copy();
        }
        return fallback;
    }

    /** Upgrade old control labels in-place without duplicating items or breaking their matchers. */
    private void normalizeLobbyItemNames(ServerPlayer player) {
        boolean changed = false;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            Component desiredName = null;
            if (isJoinGameItem(stack)) {
                desiredName = simpleLobbyItemName("Join game", ChatFormatting.GREEN);
            } else if (isHubItem(stack)) {
                desiredName = simpleLobbyItemName("Menu", ChatFormatting.YELLOW);
            } else if (isLeaveLobbyItem(stack)) {
                desiredName = simpleLobbyItemName("Forlat BlockParty", ChatFormatting.RED);
            } else if (isMusicVotingBook(stack)) {
                desiredName = simpleLobbyItemName("Stem på en sang!", ChatFormatting.YELLOW);
            }
            if (desiredName != null && !desiredName.equals(stack.get(DataComponents.CUSTOM_NAME))) {
                stack.set(DataComponents.CUSTOM_NAME, desiredName);
                changed = true;
            }
        }
        // ArenaManager calls ensureLobbyItems once per second. Do not resend the
        // entire inventory when nothing changed: repeated full syncs make hotbar
        // items visibly blink in time with the lobby countdown.
        if (changed) player.inventoryMenu.broadcastChanges();
    }

    private void ensureLeaveLobbyItem(ServerPlayer player) {
        // Podium finishers remain pinned in place for five seconds. Withhold the exit item
        // during that window so they cannot restore their inventory while the freeze is active.
        if (podiumFreezeTicks.containsKey(player.getUUID())) {
            boolean changed = false;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (isLeaveLobbyItem(player.getInventory().getItem(i))) {
                    player.getInventory().setItem(i, ItemStack.EMPTY);
                    changed = true;
                }
            }
            if (changed) player.inventoryMenu.broadcastChanges();
            return;
        }
        // Lobby inventories are cleared on join, so slot 9 is reserved for the leave control.
        // Remove any stale copies first to prevent duplication if ensureLobbyItems runs repeatedly.
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (i != 8 && isLeaveLobbyItem(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
            }
        }
        if (!isLeaveLobbyItem(player.getInventory().getItem(8))) {
            player.getInventory().setItem(8, createLeaveLobbyItem());
        }
    }

    private ItemStack createLeaveLobbyItem() {
        ItemStack dust = new ItemStack(Items.SLIME_BALL);
        dust.set(DataComponents.CUSTOM_NAME, simpleLobbyItemName("Forlat BlockParty", ChatFormatting.RED));
        return dust;
    }

    private static boolean hasLobbyItem(ServerPlayer player, java.util.function.Predicate<ItemStack> matcher) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (matcher.test(player.getInventory().getItem(i))) return true;
        }
        return false;
    }

    private void giveUniqueLobbyItem(ServerPlayer player, ItemStack item,
                                     java.util.function.Predicate<ItemStack> matcher) {
        if (hasLobbyItem(player, matcher)) return;
        int slot = -1;
        // Prefer the hotbar so the join control is immediately visible, then use main inventory.
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).isEmpty()) { slot = i; break; }
        }
        if (slot < 0) {
            for (int i = 9; i < player.getInventory().getContainerSize(); i++) {
                if (player.getInventory().getItem(i).isEmpty()) { slot = i; break; }
            }
        }
        if (slot < 0) {
            if (fullLobbyInventoryNotices.add(player.getUUID())) {
                sendSystemMessage(player, Component.literal("Inventaret er fullt. Frigjør to plasser for BlockParty Join-stjernen og Music Vote-boken.")
                        .withStyle(ChatFormatting.YELLOW));
            }
            return;
        }
        player.getInventory().setItem(slot, item);
    }

    private ItemStack createJoinGameItem() {
        ItemStack star = new ItemStack(Items.NETHER_STAR);
        star.set(DataComponents.CUSTOM_NAME, simpleLobbyItemName("Join game", ChatFormatting.GREEN));
        return star;
    }

    /** Music voting is unlocked only after the player explicitly uses the Nether Star. */
    public void unlockMusicVotingAfterStar(ServerPlayer player) {
        if (!players.contains(player.getUUID()) || !isInsideBlockPartyArea(player)) return;
        if (phase != Phase.WAITING) {
            sendSystemMessage(player, Component.literal("Musikkavstemningen er stengt. Stem før nedtellingen starter.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        musicVotingUnlocked.add(player.getUUID());
        giveMusicVotingBook(player);
        player.inventoryMenu.broadcastChanges();
        sendLiveMusicLink(player);
    }

    /** True only while the player is physically inside this arena's lobby or arena footprint. */
    public boolean isInsideBlockPartyArea(ServerPlayer player) {
        return player != null && player.serverLevel() == level
                && protectsLocation(level, player.getX(), player.getY(), player.getZ());
    }

    private void removeLobbyControlsFromInventory(ServerPlayer player) {
        boolean changed = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (isMusicVotingBook(stack) || isJoinGameItem(stack) || isLeaveLobbyItem(stack) || isHubItem(stack)) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) player.inventoryMenu.broadcastChanges();
    }

    private void giveMusicVotingBook(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack existing = player.getInventory().getItem(i);
            if (isMusicVotingBook(existing)) {
                existing.set(DataComponents.CUSTOM_NAME, simpleLobbyItemName("Stem på en sang!", ChatFormatting.YELLOW));
                return;
            }
        }
        ItemStack book = createMusicVotingBook();
        int slot = -1;
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getItem(i).isEmpty()) { slot = i; break; }
        }
        if (slot < 0) {
            for (int i = 9; i < player.getInventory().getContainerSize(); i++) {
                if (player.getInventory().getItem(i).isEmpty()) { slot = i; break; }
            }
        }
        if (slot < 0) {
            if (fullLobbyInventoryNotices.add(player.getUUID())) {
                sendSystemMessage(player, Component.literal("Kunne ikke plassere Magma Cream for musikkavstemningen.")
                        .withStyle(ChatFormatting.YELLOW));
            }
            return;
        }
        player.getInventory().setItem(slot, book);
    }

    private ItemStack createMusicVotingBook() {
        ItemStack book = new ItemStack(Items.MAGMA_CREAM);
        book.set(DataComponents.CUSTOM_NAME, simpleLobbyItemName("Stem på en sang!", ChatFormatting.YELLOW));
        return book;
    }

    private void removeMusicVotingBookFromInventory(ServerPlayer player) {
        boolean changed = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (isMusicVotingBook(player.getInventory().getItem(i))) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) player.inventoryMenu.broadcastChanges();
    }

    private void removeLobbyItemsFromInventory(ServerPlayer player) {
        int selected = player.getInventory().selected;
        boolean removedSelected = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (isMusicVotingBook(stack) || isJoinGameItem(stack) || isLeaveLobbyItem(stack)) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                if (i == selected) removedSelected = true;
            }
        }
        if (removedSelected) {
            int replacement = 0;
            for (int i = 0; i < 9; i++) {
                if (!player.getInventory().getItem(i).isEmpty()) { replacement = i; break; }
            }
            player.getInventory().selected = replacement;
        }
    }

    public void openHub(ServerPlayer player) {
        if (!isLobbyAccessibleTo(player) || !returnLocations.containsKey(player.getUUID())) {
            sendSystemMessage(player, Component.literal("HUB er bare tilgjengelig i den åpne BlockParty-lobbyen.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, menuPlayer) -> new BlockPartyHubMenu(containerId, inventory, this, (ServerPlayer) menuPlayer),
                Component.literal("BlockParty HUB")));
    }

    void handleHubMenuClick(ServerPlayer player, int slot) {
        if (!isLobbyAccessibleTo(player)) return;
        switch (slot) {
            case 10 -> PlayerStatsManager.sendProfile(player);
            case 12 -> openMusicVoting(player);
            case 14 -> PlayerStatsManager.sendLeaderboard(player);
            case 30 -> openDailyChallenges(player);
            case 34 -> openGameModeMenu(player);
            case 49 -> registerForGame(player);
            default -> { }
        }
    }

    private void openDailyChallenges(ServerPlayer player) {
        if (!isLobbyAccessibleTo(player) || !returnLocations.containsKey(player.getUUID())) return;
        // Keep the hub interaction lightweight: show the player's live challenge
        // progress directly in chat instead of opening an inventory/container GUI.
        DailyChallengeManager.open(player);
    }

    private void openGameModeMenu(ServerPlayer player) {
        if ((phase != Phase.WAITING && phase != Phase.COUNTDOWN)
                || !isLobbyAccessibleTo(player)
                || !returnLocations.containsKey(player.getUUID())) return;
        player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, menuPlayer) ->
                        new GameModeMenu(containerId, inventory, this, (ServerPlayer) menuPlayer),
                Component.literal("Velg spillmodus")));
    }

    public GameMode getPreferredGameMode(UUID playerId) {
        return preferredGameModes.getOrDefault(playerId, GameMode.CLASSIC);
    }

    public boolean hasGameModeVote(UUID playerId) {
        return preferredGameModes.containsKey(playerId);
    }

    public int getGameModeVoteCount(GameMode mode) {
        return (int) preferredGameModes.values().stream().filter(mode::equals).count();
    }

    private static GameMode selectWinningGameMode(long classic, long memory, long hardcore) {
        if (hardcore > classic && hardcore > memory) return GameMode.HARDCORE;
        if (memory > classic && memory > hardcore) return GameMode.MEMORY;
        return GameMode.CLASSIC;
    }

    private static String getGameModeName(GameMode mode) {
        return switch (mode) {
            case MEMORY -> "Memory Mode";
            case HARDCORE -> "Hardcore Mode";
            default -> "Classic";
        };
    }

    public void setPreferredGameMode(ServerPlayer player, GameMode selected) {
        if ((phase != Phase.WAITING && phase != Phase.COUNTDOWN)
                || !isLobbyAccessibleTo(player) || !returnLocations.containsKey(player.getUUID())) {
            sendSystemMessage(player, Component.literal("Spillmodus kan bare stemmes på mens lobbyen venter på neste match.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        GameMode mode = selected == null ? GameMode.CLASSIC : selected;
        preferredGameModes.put(player.getUUID(), mode);

        // A song vote may start the 10-second countdown; keep mode voting open
        // during that countdown and apply the latest majority before teleport.
        if (phase == Phase.COUNTDOWN) {
            long memory = players.stream().filter(uuid -> preferredGameModes.get(uuid) == GameMode.MEMORY).count();
            long classic = players.stream().filter(uuid -> preferredGameModes.get(uuid) == GameMode.CLASSIC).count();
            long hardcore = players.stream().filter(uuid -> preferredGameModes.get(uuid) == GameMode.HARDCORE).count();
            gameMode = selectWinningGameMode(classic, memory, hardcore);
        }
        broadcast(Component.literal(player.getGameProfile().getName() + " stemte på "
                + getGameModeName(mode) + " for neste match.")
                .withStyle(ChatFormatting.YELLOW));
        refreshOpenMusicVotingMenus();
        tryStartWhenEnoughPlayersHaveVotedForSongs(player.serverLevel().getServer());
    }


    public void openAchievements(ServerPlayer player) {
        if (!players.contains(player.getUUID()) || !returnLocations.containsKey(player.getUUID())
                || !isInsideBlockPartyArea(player)) {
            sendSystemMessage(player, Component.literal("Meld deg på med Nether Star først for å åpne achievements.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, menuPlayer) -> new AchievementMenu(containerId, inventory, (ServerPlayer) menuPlayer),
                Component.literal("BlockParty – Achievements")));
    }

    public void openMusicVoting(ServerPlayer player) {
        if (!players.contains(player.getUUID()) || !musicVotingUnlocked.contains(player.getUUID())
                || !isInsideBlockPartyArea(player)) {
            sendSystemMessage(player, Component.literal("Trykk på Nether Star i BlockParty-lobbyen for å låse opp musikkavstemningen.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (phase != Phase.WAITING) {
            sendSystemMessage(player, Component.literal("Musikkavstemningen er stengt. Stem før nedtellingen starter.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, menuPlayer) -> new MusicVotingMenu(containerId, inventory, this, (ServerPlayer) menuPlayer),
                Component.literal("BlockParty – Sangvalg")));
    }

    long getTrackVoteCount(String trackId) {
        return musicVotes.values().stream().filter(trackId::equals).count();
    }

    List<String> getTrackVoterNames(String trackId) {
        List<String> names = new ArrayList<>();
        if (level == null || level.getServer() == null) return names;
        for (UUID uuid : players) {
            if (!trackId.equals(musicVotes.get(uuid))) continue;
            ServerPlayer voter = level.getServer().getPlayerList().getPlayer(uuid);
            if (voter != null) names.add(voter.getGameProfile().getName());
        }
        return names;
    }

    private void refreshOpenMusicVotingMenus() {
        if (level == null || level.getServer() == null) return;
        for (UUID uuid : players) {
            ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(uuid);
            if (viewer != null && viewer.containerMenu instanceof MusicVotingMenu menu) {
                menu.refreshContents();
                menu.broadcastChanges();
            }
        }
    }

    String getPlayerMusicVote(UUID playerId) {
        return musicVotes.get(playerId);
    }

    int getRandomMusicVoteCount() {
        return (int) musicVotes.values().stream().filter(RANDOM_MUSIC_VOTE::equals).count();
    }

    boolean hasPlayerVoted(UUID playerId) {
        return musicVotes.containsKey(playerId);
    }

    void sendAlreadyVotedMessage(ServerPlayer player) {
        sendSystemMessage(player, Component.literal("Du har allerede stemt! Du kan bare stemme én gang per match.")
                .withStyle(ChatFormatting.RED));
    }

    public boolean voteMusic(ServerPlayer player, String trackId) {
        Track track = MusicTrackManager.get(id, trackId);
        if (track == null) {
            sendSystemMessage(player, Component.literal("Fant ikke sangen " + trackId + ".").withStyle(ChatFormatting.RED));
            return false;
        }
        return recordMusicVote(player, track.id(), false);
    }

    public boolean voteRandomMusic(ServerPlayer player) {
        return recordMusicVote(player, RANDOM_MUSIC_VOTE, true);
    }

    private boolean recordMusicVote(ServerPlayer player, String vote, boolean randomVote) {
        if (!players.contains(player.getUUID()) || !musicVotingUnlocked.contains(player.getUUID())
                || !isInsideBlockPartyArea(player)) {
            sendSystemMessage(player, Component.literal("Du må trykke på Nether Star før du kan stemme.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        if (phase != Phase.WAITING) {
            sendSystemMessage(player, Component.literal("Musikkavstemningen er stengt. Nedtellingen har begynt.")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        UUID voterId = player.getUUID();
        String previousVote = musicVotes.get(voterId);
        if (vote.equals(previousVote)) return false;

        int selectionsUsed = musicVoteChanges.getOrDefault(voterId, 0);
        if (selectionsUsed >= 3) return false;

        musicVotes.put(voterId, vote);
        if (previousVote == null) AchievementManager.record(player, "music_votes", 1);
        selectionsUsed++;
        musicVoteChanges.put(voterId, selectionsUsed);

        Track votedTrack = randomVote ? null : MusicTrackManager.get(id, vote);
        String choiceText = randomVote || votedTrack == null
                ? "en tilfeldig sang"
                : votedTrack.name() + " av " + votedTrack.artist();
        // Announce the actual selection once in chat; emphasize the song title and artist.
        Component voteAnnouncement = Component.literal(player.getGameProfile().getName() + " stemte på ")
                .withStyle(ChatFormatting.GREEN)
                .append(Component.literal(choiceText).withStyle(ChatFormatting.GREEN))
                .append(Component.literal("!").withStyle(ChatFormatting.GREEN));
        broadcast(voteAnnouncement);

        if (selectionsUsed == 3) {
            sendSystemMessage(player, Component.literal("Du kan ikke stemme flere ganger.. :-)")
                    .withStyle(ChatFormatting.RED));
        }
        if (phase == Phase.COUNTDOWN) selectedMusicTrackId = selectWinningSong();
        refreshOpenMusicVotingMenus();
        refreshDjScreen();
        tryStartWhenEnoughPlayersHaveVotedForSongs(player.serverLevel().getServer());
        openGameModeMenu(player);
        return true;
    }

    /**
     * Starts the ten-second lobby countdown once all but one active player
     * have voted for a song (with the normal minimum-player requirement).
     * Game mode is optional and defaults to Classic.
     */
    private void tryStartWhenEnoughPlayersHaveVotedForSongs(MinecraftServer server) {
        if (phase != Phase.WAITING || players.size() < MIN_PLAYERS) return;
        long requiredVotes = players.size() == 2 ? 2 : players.size() - 1;
        long songVoters = players.stream().filter(musicVotes::containsKey).count();
        if (songVoters < requiredVotes) return;
        try {
            start(server);
        } catch (IllegalStateException exception) {
            broadcast(Component.literal("Kunne ikke starte BlockParty: " + exception.getMessage())
                    .withStyle(ChatFormatting.RED));
        }
    }

    private void captureFloor() {
        if (!isConfigured()) throw new IllegalStateException("Arenaen mangler pos1, pos2 eller lobby.");
        if (pos1.getY() != pos2.getY()) throw new IllegalStateException("Pos1 og pos2 må være på samme høyde (samme Y-koordinat).");
        if (level == null) throw new IllegalStateException("Arenaens verden er ikke tilgjengelig.");

        int minX = Math.min(pos1.getX(), pos2.getX());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());
        int floorWidth = maxX - minX + 1;
        int floorDepth = maxZ - minZ + 1;
        long area = (long) floorWidth * floorDepth;
        if ("xmas".equals(id) && (floorWidth != 40 || floorDepth != 40)) {
            throw new IllegalStateException("Xmas-dansegulvet må være nøyaktig 40x40 blokker. Fant "
                    + floorWidth + "x" + floorDepth + ".");
        }
        if (area > MAX_FLOOR_BLOCKS) {
            throw new IllegalStateException("Gulvet er for stort. Maks størrelse er " + MAX_FLOOR_BLOCKS + " blokker.");
        }

        originalFloorSnapshot.clear();
        floorSnapshot.clear();
        palette.clear();
        int floorY = pos1.getY();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos pos = new BlockPos(x, floorY, z);
                BlockState state = level.getBlockState(pos);
                // Older Xmas builds reserved the leftmost column as a candy-cane
                // border. Remove its old barriers and rejoin the row to the live floor.
                if ("xmas".equals(id)) {
                    if (level.getBlockState(pos.above()).is(Blocks.BARRIER)) {
                        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
                    }
                    if (level.getBlockState(pos.above(2)).is(Blocks.BARRIER)) {
                        level.setBlock(pos.above(2), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                DyeColor color = BlockPartyColors.getColor(state);
                if (color == null || !BlockPartyColors.isConcrete(state)) {
                    originalFloorSnapshot.clear();
                    floorSnapshot.clear();
                    palette.clear();
                    throw new IllegalStateException("Dansegulvet må bestå av farget concrete (ikke ull eller terrakotta). Fant "
                            + state.getBlock().getName().getString() + " ved " + pos.toShortString() + ".");
                }
                originalFloorSnapshot.put(pos.immutable(), state);
                floorSnapshot.put(pos.immutable(), state);
                palette.add(color);
            }
        }
        if (palette.size() < 2) throw new IllegalStateException("Gulvet må inneholde minst to forskjellige farger.");
        // Classic/Memory floors use the complete concrete palette, not only the
        // colours that happened to be present in the builder's original layout.
        // Xmas keeps its intentionally curated festive palette.
        if (!"xmas".equals(id)) {
            palette.clear();
            palette.addAll(BlockPartyColors.allColors());
        }
        captureArenaAccents();
    }

 
    private void ensureXmasPlayableEdges() {
        if (level == null || pos1 == null || pos2 == null || !"xmas".equals(id)) return;
        int minX = Math.min(pos1.getX(), pos2.getX());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());
        int y = pos1.getY();

        // Every one of the 40x40 concrete tiles is playable, including all four
        // perimeter rows. Older Xmas schematics left barrier blocks above an edge;
        // clear those legacy blockers without changing the concrete floor itself.
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (x != minX && x != maxX && z != minZ && z != maxZ) continue;
                BlockPos edge = new BlockPos(x, y, z);
                if (level.getBlockState(edge.above()).is(Blocks.BARRIER)) {
                    level.setBlock(edge.above(), Blocks.AIR.defaultBlockState(), 3);
                }
                if (level.getBlockState(edge.above(2)).is(Blocks.BARRIER)) {
                    level.setBlock(edge.above(2), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    private boolean isOutsidePlayableFloor(ServerPlayer player) {
        if (player == null || pos1 == null || pos2 == null) return false;
        // All four edges of the configured dance floor are playable in both arenas.
        double minX = Math.min(pos1.getX(), pos2.getX());
        double maxX = Math.max(pos1.getX(), pos2.getX()) + 1.0;
        double minZ = Math.min(pos1.getZ(), pos2.getZ());
        double maxZ = Math.max(pos1.getZ(), pos2.getZ()) + 1.0;
        return player.getX() < minX || player.getX() >= maxX
                || player.getZ() < minZ || player.getZ() >= maxZ;
    }

    private boolean isInsideFloorAndBorder(ServerPlayer player, double margin) {
        if (player == null || pos1 == null || pos2 == null || player.serverLevel() != level) return false;
        double minX = Math.min(pos1.getX(), pos2.getX()) - margin;
        double maxX = Math.max(pos1.getX(), pos2.getX()) + 1.0 + margin;
        double minZ = Math.min(pos1.getZ(), pos2.getZ()) - margin;
        double maxZ = Math.max(pos1.getZ(), pos2.getZ()) + 1.0 + margin;
        return player.getX() >= minX && player.getX() < maxX
                && player.getZ() >= minZ && player.getZ() < maxZ;
    }

    private void tickXmasSnow(MinecraftServer server) {
        if (level == null || pos1 == null || pos2 == null || server == null) return;
        // Snowfall is limited to the outdoor dance floor and its immediate surroundings.
        // Lobby visitors never receive snow particles; all effects are particles only.
        double minX = Math.min(pos1.getX(), pos2.getX()) - 10.0;
        double maxX = Math.max(pos1.getX(), pos2.getX()) + 11.0;
        double minZ = Math.min(pos1.getZ(), pos2.getZ()) - 10.0;
        double maxZ = Math.max(pos1.getZ(), pos2.getZ()) + 11.0;
        for (int i = 0; i < 42; i++) {
            double x = minX + random.nextDouble() * (maxX - minX);
            double y = pos1.getY() + 3.0 + random.nextDouble() * 18.0;
            double z = minZ + random.nextDouble() * (maxZ - minZ);
            level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 1,
                    0.05, 0.10, 0.05, 0.003);
        }
    }

    /** Sends Color Scanner particles only to the player who collected that scanner. */
    private void tickColorScanners(MinecraftServer server) {
        if (scannerTicks.isEmpty() || targetColor == null || level == null) return;
        for (Map.Entry<UUID, Integer> entry : new HashMap<>(scannerTicks).entrySet()) {
            UUID playerId = entry.getKey();
            ServerPlayer scannerPlayer = server.getPlayerList().getPlayer(playerId);
            int remaining = entry.getValue() - 1;
            if (remaining <= 0 || scannerPlayer == null || scannerPlayer.serverLevel() != level
                    || !alive.contains(playerId)) {
                scannerTicks.remove(playerId);
                continue;
            }
            scannerTicks.put(playerId, remaining);
            if (remaining % 20 != 0) continue;
            for (Map.Entry<BlockPos, BlockState> tile : floorSnapshot.entrySet()) {
                if (BlockPartyColors.getColor(tile.getValue()) == targetColor) {
                    level.sendParticles(scannerPlayer, ParticleTypes.END_ROD, false,
                            tile.getKey().getX() + 0.5, tile.getKey().getY() + 1.08,
                            tile.getKey().getZ() + 0.5, 2, 0.18, 0.02, 0.18, 0.005);
                }
            }
        }
    }

    /** Colourful firework-like particle bursts around podium finishers for five seconds. */
    private void tickPodiumFireworks() {
        if (podiumFireworksTicks <= 0 || level == null || podiumFreezePositions.isEmpty()) return;
        if (podiumFireworksTicks % 20 == 0) {
            for (BlockPos spawn : new ArrayList<>(podiumFreezePositions.values())) {
                level.playSound(null, spawn, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 0.8F, 0.9F + random.nextFloat() * 0.25F);
                level.playSound(null, spawn, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.AMBIENT, 0.65F, 0.85F + random.nextFloat() * 0.3F);
                for (int burst = 0; burst < 3; burst++) {
                    double angle = random.nextDouble() * Math.PI * 2.0;
                    double radius = 0.8 + random.nextDouble() * 1.5;
                    double x = spawn.getX() + 0.5 + Math.cos(angle) * radius;
                    double y = spawn.getY() + 1.3 + random.nextDouble() * 2.4;
                    double z = spawn.getZ() + 0.5 + Math.sin(angle) * radius;
                    DustParticleOptions colour = new DustParticleOptions(
                            new Vector3f(0.25F + random.nextFloat() * 0.75F,
                                    0.25F + random.nextFloat() * 0.75F,
                                    0.25F + random.nextFloat() * 0.75F), 1.35F);
                    level.sendParticles(colour, x, y, z, 16, 0.28, 0.35, 0.28, 0.08);
                    level.sendParticles(ParticleTypes.FIREWORK, x, y, z, 5, 0.2, 0.25, 0.2, 0.05);
                }
            }
        }
        podiumFireworksTicks--;
    }

    private void tickLobbyDanceFloor() {
        // Automatic lobby floor painting is disabled. Arena blocks are only changed
        // by explicit generation commands or normal gameplay mechanics.
        return;
        /*
        if (level == null || !lobbySet || manuallyConfigured || "xmas".equals(id) || (phase != Phase.WAITING && phase != Phase.COUNTDOWN)) return;
        int frame = (scoreboardTick / 20) % 6;
        if (frame == lastDancePattern) return;
        lastDancePattern = frame;
        int centerX = (int) Math.floor(lobbyX);
        int minZ = (int) Math.floor(lobbyZ) - 6;
        Block[] colours = {Blocks.CYAN_CONCRETE, Blocks.PURPLE_CONCRETE, Blocks.MAGENTA_CONCRETE,
                Blocks.BLUE_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.BLACK_CONCRETE};
        for (int x = centerX - 8; x <= centerX + 8; x++) for (int z = minZ; z <= minZ + 14; z++) {
            int dx = x - centerX, dz = z - (minZ + 7), pattern;
            switch (frame) {
                case 0 -> pattern = Math.floorMod(dx + dz, 6);
                case 1 -> pattern = Math.floorMod(dx - dz, 6);
                case 2 -> pattern = Math.floorMod(dx / 2 + dz / 2, 6);
                case 3 -> pattern = Math.floorMod(Math.abs(dx) + Math.abs(dz), 6);
                case 4 -> pattern = Math.floorMod(x + scoreboardTick / 20, 6);
                default -> pattern = Math.floorMod(z + scoreboardTick / 20, 6);
            }
            BlockPos pos = new BlockPos(x, (int) Math.floor(lobbyY) - 1, z);
            BlockState desired = colours[pattern].defaultBlockState();
            if (!level.getBlockState(pos).equals(desired)) level.setBlock(pos, desired, 3);
        }
        */
    }

    private void tickFrozenPlayers(MinecraftServer server) {
        if (frozenPlayers.isEmpty()) return;
        for (Map.Entry<UUID, FreezeState> entry : new HashMap<>(frozenPlayers).entrySet()) {
            UUID uuid = entry.getKey();
            FreezeState state = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !alive.contains(uuid)) {
                frozenPlayers.remove(uuid);
                continue;
            }
            player.setPos(state.x(), state.y(), state.z());
            player.setDeltaMovement(0.0D, 0.0D, 0.0D);
            player.fallDistance = 0.0F;
            if (state.ticksLeft() <= 1) {
                frozenPlayers.remove(uuid);
                player.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.55F, 1.45F);
                sendSystemMessage(player, Component.literal("FREEZE er over!")
                        .withStyle(ChatFormatting.GREEN));
            } else frozenPlayers.put(uuid, state.tick());
        }
    }

    public void tick(MinecraftServer server) {
        scoreboardTick++;
        tickFrozenPlayers(server);
        tickPodiumFireworks();
        tickWinnerPodiumFreeze(server);
        if (podiumDisplayTicks > 0 && --podiumDisplayTicks == 0) {
            clearWinnerPodiumAtDjBooth();
            refreshLobbyDisplays();
        }
        if (scoreboardTick % 20 == 0) {
            tickLobbyDanceFloor();
            refreshActiveLobbyStatsSidebars(server);
            refreshLobbyStatsSidebarForNearbyVisitors(server);
        }
        if ("xmas".equals(id) && lobbySet && scoreboardTick % 4 == 0) tickXmasSnow(server);
        enforceBlockPartyNeeds(server);
        if (scoreboardTick % 5 == 0) {
            for (UUID uuid : new HashSet<>(players)) {
                ServerPlayer sessionPlayer = server.getPlayerList().getPlayer(uuid);
                if (sessionPlayer != null && !isInsideBlockPartyArea(sessionPlayer)) {
                    removeLobbyControlsFromInventory(sessionPlayer);
                    musicVotingUnlocked.remove(uuid);
                    musicVotes.remove(uuid);
                }
            }
        }
        // Hold the clock at 16000 throughout countdown and every active match phase.
        if (isGameInProgress() && level != null && teleportSunsetEndTime != Long.MIN_VALUE
                && level.getDayTime() != teleportSunsetEndTime) {
            level.setDayTime(teleportSunsetEndTime);
        }
        if (scoreboardTick % 20 == 0) {
            removeMobsFromProtectedArea();
            if ("xmas".equals(id)) ensureXmasPlayableEdges();
        }
        // Players are intentionally standing in the lobby during COUNTDOWN, and are
        // being moved onto the floor during TELEPORT_COUNTDOWN. Neither phase may run
        // the out-of-bounds elimination check. Start enforcing the arena bounds only
        // once the first round is actually active.
        if (phase == Phase.PREPARE || phase == Phase.FALL || phase == Phase.MEMORY_REVEAL
                || phase == Phase.MEMORY_FIND
                || phase == Phase.WAITING_FOR_COLOR || phase == Phase.FINISHING) {
            // Leaving the playable floor is an elimination, not a vanilla fall death.
            // Check every active player independently of target-contact bookkeeping so
            // jumping deliberately over the edge cannot bypass the normal elimination flow.
            for (UUID uuid : new ArrayList<>(alive)) {
                ServerPlayer active = server.getPlayerList().getPlayer(uuid);
                if (active == null) continue;
                // Lucky Landing is a proactive rescue, not a last-second death handler.
                // Rescue as soon as the player's feet pass below the dance-floor plane;
                // this runs before vanilla void/fall damage and before pending elimination
                // processing can race the rescue.
                if (luckyLanding.contains(uuid) && active.getY() <= pos1.getY() + 0.25D) {
                    rescueWithLuckyLanding(active);
                    continue;
                }
                double fallThreshold = "xmas".equals(id) ? pos1.getY() : pos1.getY() - 3.0;
                if (isOutsidePlayableFloor(active) || active.getY() <= fallThreshold) {
                    eliminate(active);
                }
            }
        }
        if (phase == Phase.PREPARE || phase == Phase.FALL || phase == Phase.MEMORY_FIND) recordTargetContacts(server);
        if (phase == Phase.WAITING && scoreboardTick % 100 == 0) refreshLobbyLeaderboard();
        // Xmas arena text is event-driven only; never poll/refresh it on a timer.
        tickMusicEffects();
        // Update the music-driven light envelope every server tick (20 Hz),
        // giving fast tracks a 50 ms control resolution instead of 100 ms.
        if (pos1 != null && pos2 != null) {
            Track stageTrack = selectedMusicTrackId == null ? null : MusicTrackManager.get(id, selectedMusicTrackId);
            double stageBpm = stageTrack == null ? 0.0 : stageTrack.bpm();
            // Use the server's elapsed playback clock so the light pulse follows the
            // selected BlockParty track rather than an unrelated world/server tick.
            long stageMusicTick = stageTrack != null && musicTicksRemaining > 0
                    ? Math.max(0L, stageTrack.durationTicks() - musicTicksRemaining) : 0L;
            ServerPlayer stageWinner = matchWinnerId == null ? null : server.getPlayerList().getPlayer(matchWinnerId);
            // The regular five-second floor countdown gets its own lighting cue.
            // Dåseduft uses its spoken musical count-in and is deliberately excluded.
            int preMatchCountdownElapsed = phase == Phase.TELEPORT_COUNTDOWN
                    && !"daseduft_i_luften".equals(selectedMusicTrackId)
                    ? Math.max(0, TELEPORT_COUNTDOWN_TICKS - timerTicks) : -1;
            StageBoxController.tick(level, pos1, pos2, regionPos1, regionPos2,
                    phase.name(), selectedMusicTrackId, stageBpm, stageTrack == null ? 0.0 : stageTrack.beatOffsetMs() / 50.0,
                    preMatchCountdownElapsed, matchWinnerId, stageWinner,
                    stageMusicTick + 12L); // 600 ms lead compensates observed audio-output latency.
        }
        tickSpecialSongScreen();
        tickColorScanners(server);
        tickPumpkinVision(server);
        if (phase == Phase.PREPARE) tickRoundEvent(server);
        switch (phase) {
            case WAITING -> { /* Waiting for the 50% music-vote threshold. */ }
            case COUNTDOWN -> {
                if (players.isEmpty()) {
                    phase = Phase.WAITING;
                    timerTicks = 0;
                    stopMusic();
                    break;
                }
                timerTicks--;
                if (timerTicks > 0 && timerTicks % 20 == 0) {
                    int secondsLeft = timerTicks / 20;
                    broadcastActionBar(Component.literal("SPILLET STARTER OM  " + secondsLeft + "  SEKUNDER")
                            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
                    if (secondsLeft <= 3) {
                        for (UUID uuid : players) {
                            ServerPlayer countdownPlayer = server.getPlayerList().getPlayer(uuid);
                            if (countdownPlayer == null) continue;
                            countdownPlayer.connection.send(new ClientboundSetTitlesAnimationPacket(0, 18, 2));
                            countdownPlayer.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Integer.toString(secondsLeft))
                                    .withStyle(ChatFormatting.YELLOW)));
                            countdownPlayer.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("GJØR DEG KLAR!")
                                    .withStyle(ChatFormatting.WHITE)));
                        }
                    }
                }
                if (timerTicks <= 0) beginMatch(server);
            }
            case TELEPORT_COUNTDOWN -> {
                if (alive.isEmpty()) {
                    declareWinner();
                    break;
                }
                timerTicks--;
                if ("daseduft_i_luften".equals(selectedMusicTrackId)) tickDaseduftCountIn();
                long countdownDuration = "daseduft_i_luften".equals(selectedMusicTrackId) ? 50L : TELEPORT_COUNTDOWN_TICKS;
                long sunsetProgress = countdownDuration - Math.max(0, timerTicks);
                long sunsetTime = teleportSunsetStartTime
                        + ((teleportSunsetEndTime - teleportSunsetStartTime) * sunsetProgress)
                        / countdownDuration;
                // Send a time-sync packet every server tick. Vanilla normally synchronizes
                // world time much less often, which makes a five-second accelerated sunset
                // appear to jump in large steps on clients even when the server clock is smooth.
                level.setDayTime(sunsetTime);
                ClientboundSetTimePacket timePacket = new ClientboundSetTimePacket(
                        level.getGameTime(), sunsetTime, false);
                for (UUID uuid : alive) {
                    ServerPlayer viewer = server.getPlayerList().getPlayer(uuid);
                    if (viewer != null) viewer.connection.send(timePacket);
                }
                if (!"daseduft_i_luften".equals(selectedMusicTrackId)
                        && timerTicks > 0 && timerTicks % 20 == 0) {
                    int secondsLeft = timerTicks / 20;
                    for (UUID uuid : alive) {
                        ServerPlayer countdownPlayer = server.getPlayerList().getPlayer(uuid);
                        if (countdownPlayer == null) continue;
                        countdownPlayer.connection.send(new ClientboundSetTitlesAnimationPacket(0, 18, 2));
                        countdownPlayer.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Integer.toString(secondsLeft))
                                .withStyle(ChatFormatting.GREEN)));
                    }
                    broadcastActionBar(Component.literal("MATCH STARTER OM  " + secondsLeft + "  SEKUNDER")
                            .withStyle(ChatFormatting.GREEN));
                }
                if (timerTicks <= 0) {
                    Track nowPlaying = selectedMusicTrackId == null ? null : MusicTrackManager.get(id, selectedMusicTrackId);
                    if (nowPlaying != null) {
                        broadcastNowPlaying(nowPlaying);
                    }
                    beginRound(server);
                }
            }
            case PREPARE -> {
                rememberTargetContacts(server);
                timerTicks--;
                if (timerTicks > 0 && timerTicks % 2 == 0) broadcastTargetHud();
                if (timerTicks > 0 && (timerTicks == 60 || timerTicks == 40 || timerTicks == 20)) {
                    float pitch = switch (timerTicks / 20) {
                        case 3 -> 1.00F;
                        case 2 -> 0.79F;
                        default -> 0.5946F;
                    };
                    playSound(SoundEvents.NOTE_BLOCK_HARP, SoundSource.PLAYERS, 0.9F, pitch);
                }
                if (timerTicks <= 0) {
                    rememberTargetContacts(server);
                    resolveRound();
                }
            }
            case FALL -> {
                timerTicks--;
                List<UUID> fallOrder = new ArrayList<>(pendingEliminations);
                // Lowest in the pit is processed first; the one still highest is treated as the latest fall.
                fallOrder.sort(java.util.Comparator.comparingDouble(uuid -> {
                    ServerPlayer candidate = server.getPlayerList().getPlayer(uuid);
                    return candidate == null ? Double.NEGATIVE_INFINITY : candidate.getY();
                }));
                for (UUID uuid : fallOrder) {
                    ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                    if (player == null) {
                        pendingEliminations.remove(uuid);
                        alive.remove(uuid);
                    } else if (isStandingOnTargetTile(player)) {
                        // A player may complete their landing just after the round timer
                        // reaches zero. The target tiles remain during FALL, so accept
                        // a genuine landing before they drop into the pit.
                        pendingEliminations.remove(uuid);
                        lastTargetContactPos.put(uuid, new BlockPos(player.blockPosition().getX(),
                                pos1.getY(), player.blockPosition().getZ()).immutable());
                        lastTargetContactTick.put(uuid, (long) scoreboardTick);
                    } else if (player.getY() < pos1.getY() - 2.5) {
                        eliminate(player);
                    }
                }
                if (timerTicks <= 0) {
                    List<UUID> remainingOrder = new ArrayList<>(pendingEliminations);
                    remainingOrder.sort(java.util.Comparator.comparingDouble(uuid -> {
                        ServerPlayer candidate = server.getPlayerList().getPlayer(uuid);
                        return candidate == null ? Double.NEGATIVE_INFINITY : candidate.getY();
                    }));
                    for (UUID uuid : remainingOrder) {
                        ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                        if (player != null) eliminate(player);
                        else {
                            pendingEliminations.remove(uuid);
                            alive.remove(uuid);
                        }
                    }
                    finishRound();
                }
            }
            case WAITING_FOR_COLOR -> {
                tickColorRain();
                timerTicks--;
                if (timerTicks > 0 && timerTicks % 20 == 0) {
                    broadcastActionBar(Component.literal("VENTER PÅ NESTE RUNDE...")
                            .withStyle(ChatFormatting.YELLOW));
                }
                if (timerTicks <= 0) {
                    if (gameMode == GameMode.MEMORY) startMemoryReveal(server);
                    else startRoundCountdown(server);
                }
            }
            case MEMORY_REVEAL -> {
                timerTicks--;
                if (timerTicks > 0 && (timerTicks == 60 || timerTicks == 40 || timerTicks == 20)) {
                    float pitch = switch (timerTicks / 20) {
                        case 3 -> 1.00F;
                        case 2 -> 0.79F;
                        default -> 0.5946F;
                    };
                    playSound(SoundEvents.NOTE_BLOCK_HARP, SoundSource.PLAYERS, 0.9F, pitch);
                }
                if (timerTicks > 0 && timerTicks % 20 == 0) {
                    broadcastActionBar(Component.literal("HUSK PLASSERINGEN!  " + (timerTicks / 20) + "  SEKUNDER")
                            .withStyle(ChatFormatting.YELLOW));
                }
                if (timerTicks <= 0) {
                    // Hide every tile visually. The original colour map remains in floorSnapshot
                    // and is the only source used by the server to judge players' positions.
                    for (BlockPos tile : floorSnapshot.keySet()) {
                        level.setBlock(tile, Blocks.GRAY_CONCRETE.defaultBlockState(), 3);
                    }
                    startMemoryFind(server);
                }
            }
            case MEMORY_FIND -> {
                rememberTargetContacts(server);
                timerTicks--;
                if (timerTicks > 0 && timerTicks % 20 == 0) {
                    broadcastActionBar(Component.literal("GULVET FALLER OM "
                            + (timerTicks / 20) + " SEKUNDER")
                            .withStyle(ChatFormatting.YELLOW));
                }
                if (timerTicks <= 0) {
                    // The find timer is also the floor-fall timer: no extra warning phase.
                    rememberTargetContacts(server);
                    resolveRound();
                }
            }
            case FINISHING -> {
                timerTicks--;
                if (timerTicks <= 0) endGame(server);
            }
        }
        if (phase == Phase.PREPARE || phase == Phase.FALL || phase == Phase.FINISHING) {
            enforceTargetHotbar(server);
        }
        if (phase != Phase.WAITING && scoreboardTick % 5 == 0) updateScoreboard(server);
    }

    /** Keep target concrete anchored in its round-specific hotbar slots; LEAP and snowball remain usable. */
    private void enforceTargetHotbar(MinecraftServer server) {
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) continue;

            if (gameMode == GameMode.HARDCORE) {
                ItemStack hiddenTarget = player.getInventory().getItem(TARGET_BLOCK_SLOT);
                if (isTargetColorBlock(hiddenTarget)) {
                    player.getInventory().setItem(TARGET_BLOCK_SLOT, ItemStack.EMPTY);
                    player.getInventory().setChanged();
                    player.inventoryMenu.broadcastChanges();
                }
            } else if (activeRoundEvent == RoundEvent.COLOR_HUNT) {
                // Color Hunt is a memory challenge: deliberately remove the answer item.
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    if (isTargetColorBlock(player.getInventory().getItem(slot))) {
                        player.getInventory().setItem(slot, ItemStack.EMPTY);
                    }
                }
                player.getInventory().setChanged();
            } else if (activeRoundEvent == RoundEvent.COLOR_CHAOS && secondaryTargetColor != null) {
                // Only repair missing/wrong items; keep the two blocks stable across ticks.
                DyeColor shownColor = fakeDisplayedColors.getOrDefault(uuid, targetColor);
                ensureColorChaosTargetItems(player, shownColor);
            } else {
                // The single target concrete always belongs in slot 5.
                ItemStack centre = player.getInventory().getItem(TARGET_BLOCK_SLOT);
                if (!isTargetColorBlock(centre)) {
                    ItemStack recovered = ItemStack.EMPTY;
                    for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                        if (slot == TARGET_BLOCK_SLOT) continue;
                        ItemStack candidate = player.getInventory().getItem(slot);
                        if (isTargetColorBlock(candidate)) {
                            recovered = candidate.copy();
                            player.getInventory().setItem(slot, ItemStack.EMPTY);
                            break;
                        }
                    }
                    DyeColor shownColor = fakeDisplayedColors.getOrDefault(uuid, targetColor);
                    if (recovered.isEmpty() && shownColor != null) {
                        recovered = new ItemStack(BlockPartyColors.getConcrete(shownColor));
                        recovered.set(DataComponents.CUSTOM_NAME, Component.literal(BlockPartyColors.displayName(shownColor))
                                .withStyle(ChatFormatting.WHITE));
                    }
                    if (!recovered.isEmpty()) player.getInventory().setItem(TARGET_BLOCK_SLOT, recovered);
                }
            }

            boolean selectedLeap = player.getInventory().selected == 0
                    && isLeapFeather(player.getInventory().getItem(0));
            boolean selectedSnowball = player.getInventory().selected == 8
                    && isKnockbackSnowball(player.getInventory().getItem(8));
            int targetSlot = activeRoundEvent == RoundEvent.COLOR_CHAOS && secondaryTargetColor != null
                    ? -1 : TARGET_BLOCK_SLOT;
            if (targetSlot >= 0 && player.getInventory().selected != targetSlot && !selectedLeap && !selectedSnowball) {
                player.getInventory().selected = targetSlot;
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(targetSlot));
            }
        }
    }

    private void beginRound(MinecraftServer server) {
        if (alive.isEmpty()) {
            declareWinner();
            return;
        }
        if (round >= getMatchRoundLimit()) {
            declareWinner();
            return;
        }

        boolean firstRound = round == 0;
        clearActivePowerUps(server);
        removeActiveBeacon();
        for (UUID uuid : alive) {
            ServerPlayer participant = server.getPlayerList().getPlayer(uuid);
            if (participant != null) {
                participant.getInventory().selected = TARGET_BLOCK_SLOT;
                participant.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(TARGET_BLOCK_SLOT));
            }
        }
        round++;
        String milestone = switch (round) {
            case 5 -> "Godt i gang!";
            case 10 -> "Halvveis til mål!";
            case 15 -> "Nå begynner det å bli alvor!";
            case 20 -> "Det lukter finale!";
            default -> null;
        };
        if (milestone != null) {
            Component notice = Component.literal(milestone).withStyle(ChatFormatting.YELLOW);
            for (UUID uuid : alive) {
                ServerPlayer dancer = server.getPlayerList().getPlayer(uuid);
                if (dancer != null) dancer.displayClientMessage(notice, true);
            }
        }
        lastTargetContactTick.clear();
        lastTargetContactPos.clear();
        // Round 1 must use the exact concrete layout captured when the arena was
        // configured. Only later rounds receive generated patterns.
        Set<DyeColor> roundColors;
        if (firstRound) {
            floorSnapshot.clear();
            floorSnapshot.putAll(originalFloorSnapshot);
            roundColors = EnumSet.noneOf(DyeColor.class);
            for (BlockState state : originalFloorSnapshot.values()) {
                DyeColor originalColor = BlockPartyColors.getColor(state);
                if (originalColor != null) roundColors.add(originalColor);
            }
        } else {
            roundColors = randomizeFloorForRound();
        }
        if (roundColors.isEmpty()) {
            declareWinner();
            return;
        }
        // YAY is a between-round reward cue only; never play it at match start.
        // Keep it deliberately quieter so it does not overpower the game audio.
        if (!firstRound) playSoundToAlive(ModSounds.YAY, 0.38F, 1.0F);

        // Apply any queued COLOR RAIN only now, on the freshly generated next-round floor.
        prepareColorRainForNextRound();

        List<DyeColor> choices = new ArrayList<>(roundColors);
        targetColor = choices.get(random.nextInt(choices.size()));
        if (choices.size() > 1 && targetColor == previousTargetColor) {
            choices.remove(targetColor);
            targetColor = choices.get(random.nextInt(choices.size()));
        }
        previousTargetColor = targetColor;
        configureRoundEvent(roundColors);

        if (firstRound) {
            if (gameMode == GameMode.MEMORY) startMemoryReveal(server);
            else startRoundCountdown(server);
        } else {
            // The full floor comes back first. Hide the target and wait one second
            // before starting this round's countdown.
            for (UUID uuid : alive) {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                if (player != null) {
                    player.getInventory().setItem(COLOR_CHAOS_LEFT_SLOT, ItemStack.EMPTY);
                    player.getInventory().setItem(TARGET_BLOCK_SLOT, ItemStack.EMPTY);
                    player.getInventory().setItem(COLOR_CHAOS_RIGHT_SLOT, ItemStack.EMPTY);
                    player.getInventory().selected = TARGET_BLOCK_SLOT;
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(TARGET_BLOCK_SLOT));
                    player.getInventory().setChanged();
                    player.inventoryMenu.broadcastChanges();
                }
            }
            phase = Phase.WAITING_FOR_COLOR;
            timerTicks = WAITING_FOR_COLOR_TICKS;
            // Replace the previous round's title immediately with the next target colour.
            updateArenaWelcomeDisplay();
            broadcastActionBar(Component.literal("VENTER PÅ NESTE RUNDE...")
                    .withStyle(ChatFormatting.YELLOW));
            updateScoreboard(server);
        }
    }

    /** Show the full, coloured floor for five seconds; the target stays server-side only. */

    private void configureRoundEvent(Set<DyeColor> roundColors) {
        activeRoundEvent = RoundEvent.NONE;
        secondaryTargetColor = null;
        roundEventElapsedTicks = 0;
        rainbowSwitchesRemaining = 0;
        rainbowSwitchDelayTicks = 0;
        rainbowRushColors.clear();
        invisibleColorsHidden = false;
        colorHuntColors.clear();
        colorHuntClueHidden = false;
        infectedFloorBlocks.clear();
        pendingTntRainBombs.clear();
        slipperyMomentum.clear();
        blizzardWindDirection = Vec3.ZERO;
        blizzardWindCycle = -1;
        if (gameMode == GameMode.MEMORY) return;
        if (blizzardRoundsRemaining > 0) {
            activeRoundEvent = RoundEvent.BLIZZARD;
            blizzardRoundsRemaining--;
            lastRoundEvent = RoundEvent.BLIZZARD;
            return;
        }
        if (round < nextEventRound) return;
        List<RoundEvent> choices = new ArrayList<>(List.of(
                RoundEvent.COLOR_CHAOS, RoundEvent.BLACKOUT, RoundEvent.RAINBOW_RUSH,
                RoundEvent.SLIPPERY_FLOOR, RoundEvent.INVISIBLE_COLORS,
                RoundEvent.COLOR_HUNT, RoundEvent.BLIZZARD, RoundEvent.COLOR_INFECTION, RoundEvent.TNT_RAIN));
        if (roundColors.size() < 3) {
            choices.remove(RoundEvent.COLOR_HUNT);
        }
        if (getRoundDurationTicks(round) < 80) {
            choices.remove(RoundEvent.RAINBOW_RUSH);
            choices.remove(RoundEvent.INVISIBLE_COLORS);
        }
        if (lastRoundEvent != RoundEvent.NONE) choices.remove(lastRoundEvent);
        if (choices.isEmpty()) choices = new ArrayList<>(List.of(RoundEvent.BLACKOUT, RoundEvent.SLIPPERY_FLOOR));
        // The first special event is always Color Infection on round 3, so players
        // encounter this mechanic early and learn how it spreads before rounds get fast.
        activeRoundEvent = round == 3 && lastRoundEvent == RoundEvent.NONE
                ? RoundEvent.COLOR_INFECTION : choices.get(random.nextInt(choices.size()));
        lastRoundEvent = activeRoundEvent;
        // Space special events farther apart: roughly four per 25-round match.
        // Blizzard may occupy two consecutive rounds, so this keeps the total
        // number of special rounds around four to five without long event chains.
        nextEventRound = round + 6 + random.nextInt(2);
        if (activeRoundEvent == RoundEvent.COLOR_CHAOS) {
            List<DyeColor> alternatives = new ArrayList<>(roundColors);
            alternatives.remove(targetColor);
            if (alternatives.isEmpty()) activeRoundEvent = RoundEvent.NONE;
            else secondaryTargetColor = alternatives.get(random.nextInt(alternatives.size()));
        } else if (activeRoundEvent == RoundEvent.COLOR_HUNT) {
            colorHuntColors.add(targetColor);
            List<DyeColor> alternatives = new ArrayList<>(roundColors);
            alternatives.remove(targetColor);
            Collections.shuffle(alternatives, random);
            for (int i = 0; i < Math.min(2, alternatives.size()); i++) colorHuntColors.add(alternatives.get(i));
            Collections.shuffle(colorHuntColors, random);
        } else if (activeRoundEvent == RoundEvent.BLIZZARD) {
            blizzardRoundsRemaining = 1;
        } else if (activeRoundEvent == RoundEvent.COLOR_INFECTION) {
            seedColorInfection();
        } else if (activeRoundEvent == RoundEvent.RAINBOW_RUSH) {
            rainbowRushColors.addAll(roundColors);
            Collections.shuffle(rainbowRushColors, random);
        }
    }

    private Component getTargetDisplayComponent() {
        if (targetColor == null) return Component.empty();
        MutableComponent component = Component.literal(BlockPartyColors.displayName(targetColor).toUpperCase(Locale.ROOT))
                .withStyle(getTargetChatFormatting(targetColor));
        if (secondaryTargetColor != null) {
            component.append(Component.literal(" OR ").withStyle(ChatFormatting.WHITE));
            component.append(Component.literal(BlockPartyColors.displayName(secondaryTargetColor).toUpperCase(Locale.ROOT))
                    .withStyle(getTargetChatFormatting(secondaryTargetColor)));
        }
        if (activeRoundEvent == RoundEvent.COLOR_HUNT) {
            if (colorHuntClueHidden) {
                return Component.literal("HUSK FARGEN DU SÅ!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
            }
            // Keep the clue short and instantly readable: show only the actual target.
            component = Component.literal("FINN ")
                    .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)
                    .append(Component.literal(BlockPartyColors.displayName(targetColor).toUpperCase(Locale.ROOT))
                            .withStyle(getTargetChatFormatting(targetColor), ChatFormatting.BOLD));
        }
        return component;
    }

    private void announceRoundEvent(MinecraftServer server) {
        if (activeRoundEvent == RoundEvent.NONE) return;
        String title = switch (activeRoundEvent) {
            case COLOR_CHAOS -> "COLOR CHAOS!";
            case BLACKOUT -> "BLACKOUT ROUND!";
            case RAINBOW_RUSH -> "RAINBOW RUSH!";
            case SLIPPERY_FLOOR -> "SLIPPERY FLOOR!";
            case INVISIBLE_COLORS -> "INVISIBLE COLORS!";
            case COLOR_HUNT -> "COLOR HUNT!";
            case BLIZZARD -> "BLIZZARD!";
            case COLOR_INFECTION -> "COLOR INFECTION!";
            case TNT_RAIN -> "TNT RAIN!";
            default -> "";
        };
        String subtitle = switch (activeRoundEvent) {
            case COLOR_CHAOS -> "To farger er trygge denne runden!";
            case BLACKOUT -> "Lysene går ut – finn målfargen!";
            case RAINBOW_RUSH -> "Alle fargene ruller i 2 sekunder før én blir valgt!";
            case SLIPPERY_FLOOR -> "Gulvet blir glatt!";
            case INVISIBLE_COLORS -> "Husk hvor målfargen ligger!";
            case COLOR_HUNT -> "Se på fargen – husk den!";
            case BLIZZARD -> "Snøstormen varer i to runder!";
            case COLOR_INFECTION -> "Infeksjonen sprer seg over gulvet!";
            case TNT_RAIN -> "Pass deg for TNT-regnet!";
            default -> "";
        };
        broadcast(Component.literal("✦ SPESIALRUNDE: " + title + " " + subtitle)
                .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) continue;
            if (activeRoundEvent == RoundEvent.COLOR_HUNT && targetColor != null) {
                // A large, colour-coded target is much faster to recognize than reading
                // a sentence while moving. Keep it visible for the full five-second clue.
                player.connection.send(new ClientboundSetTitlesAnimationPacket(2, 40, 8));
                player.connection.send(new ClientboundSetTitleTextPacket(
                        Component.literal(BlockPartyColors.displayName(targetColor).toUpperCase(Locale.ROOT))
                                .withStyle(getTargetChatFormatting(targetColor), ChatFormatting.BOLD)));
                player.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.literal("HUSK DENNE FARGEN!").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
            } else {
                player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 45, 10));
                player.connection.send(new ClientboundSetTitleTextPacket(
                        Component.literal(title).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
                player.connection.send(new ClientboundSetSubtitleTextPacket(
                        Component.literal(subtitle).withStyle(ChatFormatting.WHITE)));
            }
            if (activeRoundEvent == RoundEvent.BLACKOUT) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0, false, false, false));
            }
        }
        playSound(ModSounds.COLOR_REVEAL, SoundSource.PLAYERS, 0.9F, 0.78F);
    }

    private void tickRoundEvent(MinecraftServer server) {
        roundEventElapsedTicks++;
        switch (activeRoundEvent) {
            case RAINBOW_RUSH -> {
                // Rapidly cycle through every colour available on this floor for
                // exactly two seconds, then lock the final colour for the round.
                if (roundEventElapsedTicks > 40 || rainbowRushColors.isEmpty()
                        || roundEventElapsedTicks % 2 != 0) return;
                int colorIndex = ((roundEventElapsedTicks / 2) - 1) % rainbowRushColors.size();
                targetColor = rainbowRushColors.get(colorIndex);
                updateArenaAccents(targetColor);
                updateColorDisplay();
                updateArenaWelcomeDisplay();
                broadcastTargetHud();
                if (roundEventElapsedTicks >= 40) {
                    updateTargetItems(server);
                    playSound(ModSounds.COLOR_REVEAL, SoundSource.PLAYERS, 0.9F, 1.0F);
                }
            }
            case COLOR_HUNT -> {
                if (!colorHuntClueHidden && roundEventElapsedTicks >= 40) {
                    colorHuntClueHidden = true;
                    updateArenaWelcomeDisplay();
                    broadcastActionBar(Component.literal("FINN FARGEN!")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                    playSound(SoundEvents.NOTE_BLOCK_HARP, SoundSource.PLAYERS, 0.9F, 0.7F);
                }
            }
            case INVISIBLE_COLORS -> {
                if (!invisibleColorsHidden && roundEventElapsedTicks >= 40) {
                    invisibleColorsHidden = true;
                    for (UUID uuid : alive) {
                        ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                        if (player == null) continue;
                        cottonPickerPlayers.add(uuid);
                        applyCottonPickerView(player);
                    }
                    broadcastActionBar(Component.literal("FARGENE ER BORTE! HUSK HVOR DU SKAL STÅ!")
                            .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
                    playSound(ModSounds.COLOR_REVEAL, SoundSource.PLAYERS, 0.8F, 0.65F);
                }
            }
            case SLIPPERY_FLOOR -> tickSlipperyFloor(server);
            case BLIZZARD -> tickBlizzard(server);
            case COLOR_INFECTION -> tickColorInfection();
            case TNT_RAIN -> tickTntRain();
            default -> { }
        }
    }

    private void tickSlipperyFloor(MinecraftServer server) {
        // Vanilla ice has 0.98 slipperiness versus 0.60 for ordinary blocks.
        // The event runs after normal movement, so compensate for the normal-floor
        // drag and restore the horizontal momentum an ice surface would preserve.
        final double iceToNormalFriction = 0.98D / 0.60D;
        final double maxIceSpeed = 1.05D;
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !player.onGround() || !isInsideFloorAndBorder(player, 0.0D)) {
                slipperyMomentum.remove(uuid);
                continue;
            }
            Vec3 velocity = player.getDeltaMovement();
            double x = velocity.x * iceToNormalFriction;
            double z = velocity.z * iceToNormalFriction;
            double speed = Math.sqrt(x * x + z * z);
            if (speed > maxIceSpeed) {
                double scale = maxIceSpeed / speed;
                x *= scale;
                z *= scale;
            }
            player.setDeltaMovement(x, velocity.y, z);
            player.hurtMarked = true;
            slipperyMomentum.put(uuid, new Vec3(x, 0.0D, z));
        }
    }

    private void tickBlizzard(MinecraftServer server) {
        // Each cycle is a 2.5-second gust followed by a 1.25-second lull.
        // The direction remains stable during the gust so players can read and react to it.
        final int cycleLength = 75;
        final int gustLength = 50;
        int cycle = roundEventElapsedTicks / cycleLength;
        int cycleTick = roundEventElapsedTicks % cycleLength;
        if (cycle != blizzardWindCycle) {
            blizzardWindCycle = cycle;
            double angle = random.nextDouble() * Math.PI * 2.0D;
            blizzardWindDirection = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
        }
        boolean gusting = cycleTick < gustLength;
        boolean whiteout = roundEventElapsedTicks % 160 < 22;

        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !isInsideFloorAndBorder(player, 2.0D)) continue;

            // Snow travels in the current wind direction; denser bursts create short
            // whiteout moments without applying blindness or hiding the target UI.
            if (roundEventElapsedTicks % 2 == 0) {
                int snowCount = whiteout ? 68 : 34;
                double spread = whiteout ? 3.8D : 2.8D;
                for (int i = 0; i < snowCount; i++) {
                    double x = player.getX() + (random.nextDouble() - 0.5D) * spread * 2.0D;
                    double y = player.getY() + 0.4D + random.nextDouble() * 2.8D;
                    double z = player.getZ() + (random.nextDouble() - 0.5D) * spread * 2.0D;
                    double drift = gusting ? 0.20D : 0.07D;
                    level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 0,
                            blizzardWindDirection.x * drift, -0.035D,
                            blizzardWindDirection.z * drift, 1.0D);
                }
                if (whiteout) {
                    level.sendParticles(ParticleTypes.WHITE_ASH, player.getX(), player.getY() + 1.0D,
                            player.getZ(), 18, 2.4D, 1.5D, 2.4D, 0.015D);
                }
            }

            if (gusting) {
                Vec3 velocity = player.getDeltaMovement();
                double windX = velocity.x + blizzardWindDirection.x * 0.008D;
                double windZ = velocity.z + blizzardWindDirection.z * 0.008D;
                double horizontalSpeed = Math.sqrt(windX * windX + windZ * windZ);
                if (horizontalSpeed > 0.30D) {
                    double scale = 0.30D / horizontalSpeed;
                    windX *= scale;
                    windZ *= scale;
                }
                player.setDeltaMovement(windX, velocity.y, windZ);
                player.hurtMarked = true;
            }

            // A visible cloud marks the start of each new gust.
            if (cycleTick == 0) {
                level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.5D,
                        player.getZ(), 18, 1.0D, 0.3D, 1.0D, 0.025D);
            }
        }
    }

    private void seedColorInfection() {
        infectedFloorBlocks.clear();
        if (floorSnapshot.isEmpty() || targetColor == null) return;
        List<BlockPos> safeTiles = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockState> entry : floorSnapshot.entrySet()) {
            if (BlockPartyColors.getColor(entry.getValue()) == targetColor) safeTiles.add(entry.getKey());
        }
        if (safeTiles.isEmpty()) return;
        BlockPos seed = safeTiles.get(random.nextInt(safeTiles.size()));
        infectedFloorBlocks.add(seed.immutable());
        level.setBlock(seed, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
    }

    private void tickColorInfection() {
        // Infection advances five times per second and can spread from many
        // infected tiles in the same pulse. A hard cap keeps large floors safe.
        if (roundEventElapsedTicks % 4 != 0 || infectedFloorBlocks.isEmpty()) return;
        final int maxNewInfectionsPerPulse = 12;
        final int maxPerSource = 2;
        int infectedThisPulse = 0;
        List<BlockPos> frontier = new ArrayList<>(infectedFloorBlocks);
        Collections.shuffle(frontier, random);
        for (BlockPos source : frontier) {
            List<BlockPos> candidates = new ArrayList<>();
            for (Direction direction : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST)) {
                BlockPos next = source.relative(direction);
                if (floorSnapshot.containsKey(next) && !infectedFloorBlocks.contains(next)) candidates.add(next);
            }
            Collections.shuffle(candidates, random);
            int infectedFromSource = 0;
            for (BlockPos next : candidates) {
                if (infectedThisPulse >= maxNewInfectionsPerPulse) return;
                if (infectedFromSource >= maxPerSource) break;
                if (!infectedFloorBlocks.add(next.immutable())) continue;
                level.setBlock(next, Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                        next.getX() + 0.5D, next.getY() + 1.0D, next.getZ() + 0.5D, 10,
                        0.3D, 0.2D, 0.3D, 0.05D);
                infectedFromSource++;
                infectedThisPulse++;
            }
        }
    }

    private void tickTntRain() {
        // One bomb every two seconds; this event should add pressure, not demolish the arena.
        if (roundEventElapsedTicks % 40 == 1 && !floorSnapshot.isEmpty()) {
            List<BlockPos> tiles = new ArrayList<>();
            for (BlockPos tile : floorSnapshot.keySet()) {
                if (BlockPartyColors.isConcrete(level.getBlockState(tile)) && !pendingTntRainBombs.containsKey(tile)) {
                    tiles.add(tile);
                }
            }
            Collections.shuffle(tiles, random);
            int bombsToSpawn = Math.min(1, tiles.size());
            for (int i = 0; i < bombsToSpawn; i++) {
                pendingTntRainBombs.put(tiles.get(i).immutable(), 8);
            }
        }
        for (Map.Entry<BlockPos, Integer> entry : new HashMap<>(pendingTntRainBombs).entrySet()) {
            BlockPos pos = entry.getKey();
            int ticksLeft = entry.getValue() - 1;
            if (ticksLeft > 0) {
                pendingTntRainBombs.put(pos, ticksLeft);
                double y = pos1.getY() + 3.0D + ticksLeft * 0.12D;
                level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.TNT.defaultBlockState()),
                        pos.getX() + 0.5D, y, pos.getZ() + 0.5D, 10, 0.12D, 0.08D, 0.12D, 0.01D);
                continue;
            }
            pendingTntRainBombs.remove(pos);
            level.sendParticles(ParticleTypes.EXPLOSION, pos.getX() + 0.5D, pos.getY() + 0.25D,
                    pos.getZ() + 0.5D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.getX() + 0.5D, pos.getY() + 0.25D,
                    pos.getZ() + 0.5D, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 0.7F, 1.0F);
            for (BlockPos floorPos : floorSnapshot.keySet()) {
                if (floorPos.distSqr(pos) > 1.0D) continue;
                if (BlockPartyColors.isConcrete(level.getBlockState(floorPos))) level.setBlock(floorPos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    private void startMemoryReveal(MinecraftServer server) {
        phase = Phase.MEMORY_REVEAL;
        timerTicks = getMemoryRevealDurationTicks(round);
        // Clear any target-name hologram left by a previous Classic match.
        if (displayCenter != null) {
            AABB targetArea = new AABB(displayCenter.getX() - 64, displayCenter.getY() - 16, displayCenter.getZ() - 8,
                    displayCenter.getX() + 64, displayCenter.getY() + 16, displayCenter.getZ() + 12);
            for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, targetArea,
                    entity -> entity.getTags().contains("bp_target_" + id))) old.discard();
        }
        updateArenaAccents(targetColor);
        updateArenaWelcomeDisplay();
        updateColorDisplay();
        showMemoryTargetToPlayers(server);

        if (musicPaused) resumeMusic();
        else if (activeMusicId == null && !musicFinished) playSelectedMusic();
        updateScoreboard(server);
    }

    /** The floor is now completely grey; remove the hint item so the find phase tests memory only. */
    private void startMemoryFind(MinecraftServer server) {
        clearMemoryTargetItems(server);
        phase = Phase.MEMORY_FIND;
        timerTicks = getMemoryFindDurationTicks(round);
        broadcast(Component.literal("Gulvet forsvinner straks. Still deg på riktig farge nå!")
                .withStyle(ChatFormatting.YELLOW));
        broadcastActionBar(Component.literal("GULVET FALLER OM "
                + formatSeconds(timerTicks) + " SEKUNDER")
                .withStyle(ChatFormatting.YELLOW));
        updateScoreboard(server);
    }

    /** Reveals the target and starts the exact round timer after the one-second floor wait. */
    private void startRoundCountdown(MinecraftServer server) {
        updateArenaAccents(targetColor);
        updateTargetItems(server);
        updateColorDisplay();
        timerTicks = getRoundDurationTicks(round);
        phase = Phase.PREPARE;
        if (activeRoundEvent == RoundEvent.RAINBOW_RUSH) {
            rainbowSwitchesRemaining = 2;
            rainbowSwitchDelayTicks = 12;
        }
        announceRoundEvent(server);
        updateArenaWelcomeDisplay();
        if (musicPaused) resumeMusic();
        else if (activeMusicId == null && !musicFinished) playSelectedMusic();
        broadcastTargetHud();
        playSound(ModSounds.COLOR_REVEAL, SoundSource.PLAYERS, 0.8F, 1.0F);
        playSound(ModSounds.ROUND_START, SoundSource.PLAYERS, 0.55F, 1.0F);
        spawnPowerUpBeacons(5);
        updateScoreboard(server);
    }

    /** Selects random replacement tiles in cells distributed across the complete dance floor. */
    private void prepareColorRainForNextRound() {
        pendingColorRainBlocks.clear();
        if (gameMode == GameMode.MEMORY || colorRainCharges <= 0 || level == null
                || floorSnapshot.isEmpty() || palette.size() < 2) {
            colorRainCharges = 0;
            return;
        }
        int rainCharges = colorRainCharges;
        colorRainCharges = 0;

        int minX = Math.min(pos1.getX(), pos2.getX());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        int targetCount = Math.min(floorSnapshot.size(),
                Math.max(1, (int) Math.ceil(floorSnapshot.size() * Math.min(0.60D, 0.20D * rainCharges))));
        int columns = Math.min(width, Math.max(1,
                (int) Math.ceil(Math.sqrt(targetCount * width / (double) depth))));
        int rows = Math.min(depth, Math.max(1, (int) Math.ceil(targetCount / (double) columns)));

        for (int row = 0; row < rows && pendingColorRainBlocks.size() < targetCount; row++) {
            int z0 = minZ + row * depth / rows;
            int z1 = minZ + (row + 1) * depth / rows - 1;
            for (int column = 0; column < columns && pendingColorRainBlocks.size() < targetCount; column++) {
                int x0 = minX + column * width / columns;
                int x1 = minX + (column + 1) * width / columns - 1;
                List<BlockPos> cell = floorSnapshot.keySet().stream()
                        .filter(pos -> pos.getX() >= x0 && pos.getX() <= x1
                                && pos.getZ() >= z0 && pos.getZ() <= z1)
                        .toList();
                if (cell.isEmpty()) continue;
                BlockPos tile = cell.get(random.nextInt(cell.size())).immutable();

                DyeColor currentColor = BlockPartyColors.getColor(floorSnapshot.get(tile));
                List<DyeColor> alternatives = new ArrayList<>(palette);
                alternatives.remove(currentColor);
                if (alternatives.isEmpty()) continue;
                DyeColor rainColor = alternatives.get(random.nextInt(alternatives.size()));
                BlockState newState = BlockPartyColors.getConcrete(rainColor).defaultBlockState();
                floorSnapshot.put(tile, newState);
                pendingColorRainBlocks.add(Map.entry(tile, newState));
            }
        }

        if (!pendingColorRainBlocks.isEmpty()) {
            broadcast(Component.literal("COLOR RAIN!")
                    .withStyle(ChatFormatting.GREEN));
        }
    }

    /** Releases actual vanilla snowball entities from above the floor, recolouring each tile as it rains. */
    private void tickColorRain() {
        if (level == null || pendingColorRainBlocks.isEmpty()) return;
        int ticksLeft = Math.max(1, timerTicks);
        int batchSize = Math.max(1, (int) Math.ceil(pendingColorRainBlocks.size() / (double) ticksLeft));
        for (int i = 0; i < batchSize && !pendingColorRainBlocks.isEmpty(); i++) {
            Map.Entry<BlockPos, BlockState> falling = pendingColorRainBlocks.remove(0);
            BlockPos tile = falling.getKey();
            BlockState state = falling.getValue();

            // A real Snowball projectile (not particles or falling-dust) drops vertically
            // from ten blocks above the exact tile being recoloured.
            Snowball snowball = new Snowball(level,
                    tile.getX() + 0.5D, tile.getY() + 10.0D, tile.getZ() + 0.5D);
            snowball.setDeltaMovement(0.0D, -0.85D, 0.0D);
            snowball.setNoGravity(false);
            level.addFreshEntity(snowball);
            level.setBlock(tile, state, 3);
        }
    }

    /** INNI (1s), blank (1s), HODET (1s), blank (1s), DITT! (1s), blank (2s). */
    private void tickSpecialSongScreen() {
        if (!"inni_hodet_ditt".equals(selectedMusicTrackId)
                || (phase != Phase.PREPARE && phase != Phase.FALL && phase != Phase.WAITING_FOR_COLOR)) return;
        int oldFrame = Math.floorMod(specialScreenTicks, 140) / 20;
        specialScreenTicks = (specialScreenTicks + 1) % 140;
        int newFrame = Math.floorMod(specialScreenTicks, 140) / 20;
        if (oldFrame != newFrame) updateColorDisplay();
    }

    private void broadcastTargetHud() {
        if (targetColor == null || level == null) return;
        ChatFormatting color = getTargetChatFormatting(targetColor);
        int remainingSeconds = Math.max(1, Math.min(10, (timerTicks + 19) / 20));
        String filled = "■".repeat(remainingSeconds);
        String empty = "■".repeat(10 - remainingSeconds);
        MutableComponent hud = Component.literal("      ");
        if (gameMode != GameMode.HARDCORE) {
            hud.append(getTargetDisplayComponent()).append(Component.literal("  "));
        }
        hud.append(Component.literal(formatSeconds(Math.max(0, timerTicks)) + "s  ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(filled).withStyle(color))
                .append(Component.literal(empty).withStyle(ChatFormatting.DARK_GRAY));
        for (UUID uuid : players) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) player.displayClientMessage(hud, true);
        }
    }

    private void refreshActiveLobbyStatsSidebars(MinecraftServer server) {
        if (server == null || ACTIVE_LOBBY_STATS_VIEWERS.isEmpty()) return;
        for (UUID uuid : new HashSet<>(ACTIVE_LOBBY_STATS_VIEWERS)) {
            ServerPlayer viewer = server.getPlayerList().getPlayer(uuid);
            if (viewer == null || players.contains(uuid)) continue;

            // Lobby statistics are strictly location-scoped. Check every configured
            // arena so visiting another BlockParty lobby does not hide its sidebar.
            boolean insideAnyLobby = ArenaManager.get().getAll().stream()
                    .anyMatch(arena -> arena.isInsideLobbyArea(viewer));
            if (insideAnyLobby) {
                showLobbyStatsSidebar(viewer);
            } else {
                ACTIVE_LOBBY_STATS_VIEWERS.remove(uuid);
                viewer.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, null));
            }
        }
    }

    private void refreshLobbyStatsSidebarForNearbyVisitors(MinecraftServer server) {
        if (server == null || !lobbySet) return;
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (players.contains(viewer.getUUID()) || !isInsideLobbyArea(viewer)) continue;
            if (!ACTIVE_LOBBY_STATS_VIEWERS.contains(viewer.getUUID())) {
                showLobbyStatsSidebar(viewer);
            } else {
                Objective objective = lobbyStatsObjectives.get(viewer.getUUID());
                if (objective != null) {
                    viewer.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective));
                }
            }
        }
    }

    private void showLobbyStatsSidebar(ServerPlayer player) {
        if (player == null || level == null || player.getServer() == null) return;
        Scoreboard scoreboard = player.getServer().getScoreboard();
        Objective objective = lobbyStatsObjectives.get(player.getUUID());
        boolean objectiveCreated = false;
        if (objective == null) {
            String objectiveId = "bp_ls_" + player.getUUID().toString().replace("-", "").substring(0, 8);
            objective = scoreboard.getObjective(objectiveId);
            if (objective == null) {
                objective = scoreboard.addObjective(objectiveId, ObjectiveCriteria.DUMMY,
                        Component.literal("Dine BP Stats").withStyle(ChatFormatting.YELLOW),
                        ObjectiveCriteria.RenderType.INTEGER, false, null);
                objectiveCreated = true;
            }
            lobbyStatsObjectives.put(player.getUUID(), objective);
        }
        // Also refresh the display name when an objective already exists from an older session.
        objective.setDisplayName(Component.literal("Dine BP Stats")
                .withStyle(ChatFormatting.YELLOW));
        ACTIVE_LOBBY_STATS_VIEWERS.add(player.getUUID());
        PlayerStatsManager.PlayerRecord record = PlayerStatsManager.getRecord(player.getUUID());
        PlayerStatsManager.Rank rank = PlayerStatsManager.getRank(record.points());
        // Each row has the same measured total width: labels begin at X=0 and values
        // share the same absolute right edge. The gap is filled by exact-width invisible glyphs.
        String[] labels = {"Points", "Games Played", "Placings", "Victories"};
        int[] values = {record.points(), record.gamesPlayed(), record.podiums(), record.wins()};
        int widestLabel = 0;
        int widestValue = 0;
        for (int i = 0; i < labels.length; i++) {
            widestLabel = Math.max(widestLabel, minecraftTextWidth(labels[i]));
            widestValue = Math.max(widestValue, minecraftTextWidth(Integer.toString(values[i])));
        }
        int statsRowWidth = widestLabel + 8 + widestValue;
        Component[] rows = new Component[labels.length];
        for (int i = 0; i < labels.length; i++) {
            rows[i] = alignedLobbyStat(labels[i], values[i], statsRowWidth);
        }
        boolean objectiveAlreadyKnown = lobbyStatsObjectivesKnownByClient.contains(player.getUUID());
        if (!objectiveAlreadyKnown && !objectiveCreated) {
            // A reconnecting client does not retain private objectives from its previous connection.
            player.connection.send(new ClientboundSetObjectivePacket(objective, ClientboundSetObjectivePacket.METHOD_ADD));
        } else if (objectiveAlreadyKnown) {
            player.connection.send(new ClientboundSetObjectivePacket(objective, ClientboundSetObjectivePacket.METHOD_CHANGE));
        }
        lobbyStatsObjectivesKnownByClient.add(player.getUUID());
        String uuidHex = player.getUUID().toString().replace("-", "").substring(0, 16);
        for (int i = 0; i < rows.length; i++) {
            // Formatting-only holder names render no visible text; each player's entries are unique.
            StringBuilder hiddenEntry = new StringBuilder();
            for (int n = 0; n < uuidHex.length(); n++) {
                hiddenEntry.append('\u00A7').append(uuidHex.charAt(n));
            }
            hiddenEntry.append('\u00A7').append("0123456789abcdef".charAt(i));
            String entryName = hiddenEntry.toString();
            ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(entryName), objective);
            score.set(rows.length - i);
            // Put the visible row directly on the score itself. Relying on team
            // prefixes for the text can leave a blank sidebar on clients when the
            // private objective is sent separately from the shared scoreboard.
            score.display(rows[i]);
            score.numberFormatOverride(BlankFormat.INSTANCE);
            // Explicitly replay every row because the shared objective may survive a reconnect.
            player.connection.send(new ClientboundSetScorePacket(entryName, objective.getName(),
                    rows.length - i, Optional.of(rows[i]), Optional.of(BlankFormat.INSTANCE)));
        }
        player.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, objective));
    }

    private static Component alignedLobbyStat(String label, int value, int rowWidth) {
        String valueText = Integer.toString(value);
        int spacerWidth = Math.max(0, rowWidth - minecraftTextWidth(label) - minecraftTextWidth(valueText));
        return Component.literal(label).withStyle(ChatFormatting.AQUA)
                .append(pixelSpacer(spacerWidth))
                .append(Component.literal(valueText).withStyle(ChatFormatting.RED));
    }

    /**
     * Uses the mod's private-use space glyphs. Each glyph has an exact 1-8 px advance,
     * so padding is invisible, exact, and does not rely on normal spaces or fallback fonts.
     */
    private static MutableComponent pixelSpacer(int pixels) {
        StringBuilder spacer = new StringBuilder();
        while (pixels > 0) {
            int width = Math.min(8, pixels);
            spacer.append((char) (0xE000 + width - 1));
            pixels -= width;
        }
        return Component.literal(spacer.toString()).withStyle(style ->
                style.withFont(ResourceLocation.fromNamespaceAndPath(BlockPartyMod.MOD_ID, "stats")));
    }

    /** Exact Mojangles advances for the ASCII characters used in BP Stats. */
    private static int minecraftTextWidth(String text) {
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            width += switch (ch) {
                case ' ' -> 4;
                case '!', '\'', ',', '.', ':', '|', 'i' -> 2;
                case '"', '(', ')', '*', 'I', '[', ']', '{', '}', 't' -> 4;
                case '<', '>', 'f', 'k' -> 5;
                case '@', '~' -> 7;
                case 'l' -> 3;
                default -> 6;
            };
        }
        return width;
    }

    private void hideLobbyStatsSidebar(MinecraftServer server) {
        if (server == null) return;
        // Only hide lobby statistics for players who are actually entering this match.
        // Other visitors must keep their private lobby sidebar, including visitors in
        // the other arena's lobby.
        for (UUID uuid : players) {
            if (!ACTIVE_LOBBY_STATS_VIEWERS.remove(uuid)) continue;
            ServerPlayer viewer = server.getPlayerList().getPlayer(uuid);
            if (viewer != null) {
                viewer.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, null));
            }
        }
    }

    private void showScoreboard(MinecraftServer server) {
        Scoreboard scoreboard = server.getScoreboard();
        Objective current = scoreboard.getObjective("bp_match");
        if (current == null) {
            current = scoreboard.addObjective("bp_match", ObjectiveCriteria.DUMMY,
                    blockPartyBrand(),
                    ObjectiveCriteria.RenderType.INTEGER, false, null);
        } else {
            current.setDisplayName(blockPartyBrand());
        }
        sidebarObjective = current;

        // Register the objective in the server scoreboard's tracked SIDEBAR slot.
        // Per-player visibility is then enforced by ArenaManager immediately after
        // the arena tick; this ensures objective/score packets are actually tracked
        // and delivered to clients (a display-only packet is not sufficient).
        scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, sidebarObjective);
        updateScoreboard(server);
    }

    private void updateScoreboard(MinecraftServer server) {
        if (sidebarObjective == null) return;
        Scoreboard scoreboard = server.getScoreboard();

        ServerPlayer profilePlayer = null;
        for (UUID uuid : players) {
            profilePlayer = server.getPlayerList().getPlayer(uuid);
            if (profilePlayer != null) break;
        }
        int matchPoints = profilePlayer == null ? 0 : matchProgressionPoints.getOrDefault(profilePlayer.getUUID(), 0);
        int personalPowerups = profilePlayer == null ? 0 : powerupsCollected.getOrDefault(profilePlayer.getUUID(), 0);
        // Show the configured round duration, not the live countdown timer.
        String roundSpeed = formatSeconds(getRoundDurationTicks(Math.max(1, round))) + "s";

        String[] ids = {
                "bp_line_0", "bp_line_1", "bp_line_2", "bp_line_3", "bp_line_4",
                "bp_line_5", "bp_line_6", "bp_line_7", "bp_line_8", "bp_line_9", "bp_line_10"
        };
        Component roundLine = Component.literal("Round: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(Integer.toString(round)).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" / ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(Integer.toString(getMatchRoundLimit())).withStyle(ChatFormatting.GRAY));
        Component speedLine = Component.literal("Round Speed: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(roundSpeed).withStyle(ChatFormatting.GRAY));
        Component findLine = Component.literal("Find: ").withStyle(ChatFormatting.YELLOW)
                .append(targetColor == null ? Component.literal("—") : getTargetDisplayComponent());
        Component pointsLine = Component.literal("Points: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(Integer.toString(matchPoints)).withStyle(ChatFormatting.GRAY));
        Component powerupsLine = Component.literal("Power-Ups: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(Integer.toString(personalPowerups)).withStyle(ChatFormatting.GRAY));

        Component[] lines = gameMode == GameMode.MEMORY
                ? new Component[] {
                    Component.literal(" "),
                    Component.literal("Dancers Left").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    Component.literal(alive.size() + " Dancers").withStyle(ChatFormatting.GRAY),
                    Component.literal(" "),
                    Component.literal("Game Info").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    findLine,
                    Component.literal(" "),
                    Component.literal("Your Stats").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    pointsLine,
                    powerupsLine
                }
                : new Component[] {
                    Component.literal(" "),
                    Component.literal("Dancers Left").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    Component.literal(alive.size() + " Dancers").withStyle(ChatFormatting.GRAY),
                    Component.literal(" "),
                    Component.literal("Game Info").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    roundLine,
                    speedLine,
                    Component.literal(" "),
                    Component.literal("Your Stats").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    pointsLine,
                    powerupsLine
                };
        for (int i = 0; i < lines.length; i++) {
            ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(ids[i]), sidebarObjective);
            score.set(lines.length - i);
            score.display(lines[i]);
            score.numberFormatOverride(BlankFormat.INSTANCE);
        }
        // Remove rows not used by the shorter Memory Mode layout.
        for (int i = lines.length; i < ids.length; i++) {
            scoreboard.resetSinglePlayerScore(ScoreHolder.forNameOnly(ids[i]), sidebarObjective);
        }
    }

    private void hideScoreboard(MinecraftServer server) {
        if (sidebarObjective == null) return;
        // Clear the match sidebar only for this arena's participants. Other arenas
        // manage their own participants and must not have their sidebar cleared here.
        for (UUID uuid : players) {
            ServerPlayer participant = server.getPlayerList().getPlayer(uuid);
            if (participant == null) continue;
            Objective lobbyObjective = ACTIVE_LOBBY_STATS_VIEWERS.contains(uuid)
                    ? lobbyStatsObjectives.get(uuid) : null;
            participant.connection.send(new ClientboundSetDisplayObjectivePacket(
                    DisplaySlot.SIDEBAR, lobbyObjective));
        }
        if (server.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR) == sidebarObjective) {
            server.getScoreboard().setDisplayObjective(DisplaySlot.SIDEBAR, null);
        }
        sidebarObjective = null;
        previousSidebarObjective = null;
    }

    /** Repaints the same tile positions with a newly randomized color arrangement and pattern. */
    private Set<DyeColor> randomizeFloorForRound() {
        List<DyeColor> colors = new ArrayList<>(palette);
        Collections.shuffle(colors, random);
        if (colors.isEmpty()) return Set.of();

        int minX = Math.min(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int width = Math.abs(pos2.getX() - pos1.getX()) + 1;
        int depth = Math.abs(pos2.getZ() - pos1.getZ()) + 1;
        int centerX = width / 2;
        int centerZ = depth / 2;
        // Main starts with readable shapes, then progressively unlocks denser,
        // more irregular layouts. The wider pools prevent the same few easy designs
        // from dominating the 25-round match. Xmas keeps its existing progression.
        int minPattern = "xmas".equals(id)
                ? (round <= 5 ? 0 : round <= 10 ? 4 : round <= 15 ? 8 : round <= 20 ? 12 : 16)
                : (round <= 5 ? 0 : round <= 10 ? 6 : round <= 15 ? 12 : round <= 20 ? 19 : 24);
        int maxPattern = "xmas".equals(id)
                ? (round <= 5 ? 11 : round <= 10 ? 19 : round <= 15 ? 25 : round <= 20 ? 29 : 31)
                : (round <= 5 ? 12 : round <= 10 ? 22 : round <= 15 ? 35 : round <= 20 ? 51 : 67);
        int patternCount = maxPattern - minPattern + 1;
        int pattern;
        // Xmas occasionally gets a dedicated festive pixel-art motif instead of
        // the normal geometric pattern. Keep the regular patterns in rotation too.
        if ("xmas".equals(id) && random.nextInt(3) == 0) {
            pattern = 32 + random.nextInt(19);
        } else {
            pattern = minPattern + random.nextInt(patternCount);
        }
        int rerolls = 0;
        while (recentPatterns.contains(pattern) && rerolls++ < 18) {
            if ("xmas".equals(id) && random.nextInt(3) == 0) pattern = 32 + random.nextInt(19);
            else pattern = minPattern + random.nextInt(patternCount);
        }
        previousPattern = pattern;
        recentPatterns.add(pattern);
        if (recentPatterns.size() > 3) recentPatterns.remove(0);
        int offset = random.nextInt(colors.size());
        int twist = random.nextInt(4);
        Set<DyeColor> used = EnumSet.noneOf(DyeColor.class);

        for (BlockPos pos : new ArrayList<>(originalFloorSnapshot.keySet())) {
            int x = pos.getX() - minX;
            int z = pos.getZ() - minZ;
            int dx = x - centerX;
            int dz = z - centerZ;
            int ax = Math.abs(dx);
            int az = Math.abs(dz);
            int ring = Math.max(ax, az);
            int distance = ax + az;
            int diagonal = x + z;
            int index;
            switch (pattern) {
                case 0 -> index = (ring / 2 + twist) % colors.size(); // broad concentric squares
                case 1 -> index = Math.floorMod((int) Math.floor(Math.atan2(dz, dx) * 4.0 + Math.sqrt(dx * dx + dz * dz) / 2.5 + twist), colors.size()); // spiral
                case 2 -> index = ((x / 3) + (z / 3) + twist) % colors.size(); // checkerboard
                case 3 -> index = (int) Math.floorMod((diagonal / 3) + twist, colors.size()); // diagonal bands
                case 4 -> index = ((x / 4) % 2 == 0 ? z / 2 : (depth - 1 - z) / 2) + twist; // woven lanes
                case 5 -> index = (distance / 3 + twist) % colors.size(); // diamond rings
                case 6 -> index = Math.floorMod((int) Math.floor(Math.atan2(dz, dx) * colors.size() / (Math.PI * 2.0) + twist), colors.size()); // radial color wheel
                case 7 -> index = ((ax / 3) * 3 + (az / 3) + twist) % colors.size(); // nested blocks
                case 8 -> index = (ax <= 2 || az <= 2 ? 0 : (ring / 3 + twist)) % colors.size(); // cross with outer bands
                case 9 -> index = ((int) Math.floor((Math.sin(x / 3.0 + twist) + Math.cos(z / 3.0) + 2.0) * 3.0) + twist) % colors.size(); // flowing waves
                case 10 -> index = ((dx * dz >= 0 ? 0 : colors.size() / 2) + (ring / 3) + twist) % colors.size(); // pinwheel quadrants
                case 11 -> index = ((x / 5) % 2 == 0 ? z / 3 : (depth - 1 - z) / 3) + (x / 5) + twist; // interlocking maze
                case 12 -> index = x + 2 * z + twist; // tight diagonal stripes
                case 13 -> index = (x ^ z ^ twist); // one-tile checker pattern
                case 14 -> index = x * 3 + z * 5 + (x * z) % 7 + twist; // fractured mosaic
                case 15 -> {
                    int cell = round >= 20 ? 2 : 3;
                    int tileX = x / cell, tileZ = z / cell;
                    index = tileX * 7 + tileZ * 11 + (tileX * tileZ) % 5 + twist;
                } // fractured tilework
                case 16 -> index = (int) Math.floor((Math.sin(x * 0.34 + twist) + Math.sin(z * 0.29)
                        + Math.cos((x + z) * 0.17) + 3.0) * 2.8);
                case 17 -> {
                    int aRing = Math.max(Math.abs(dx + 7), Math.abs(dz - 5));
                    int bRing = Math.max(Math.abs(dx - 7), Math.abs(dz + 5));
                    index = Math.min(aRing, bRing) / 2 + (aRing < bRing ? 0 : colors.size() / 2) + twist;
                } // twin offset targets
                case 18 -> {
                    int band = Math.floorMod(x * 3 + z * 5 + (x * z) / 9, 17);
                    index = band + (int) Math.floor(Math.sin((x - z) * 0.42) * 3) + twist;
                }
                case 19 -> {
                    int cell = round < 15 ? 3 : 2;
                    int tileX = x / cell, tileZ = z / cell;
                    index = (tileX ^ (tileZ * 3) ^ ((tileX * tileZ) % 11)) + twist;
                } // irregular pixel mosaic
                case 20 -> {
                    double d1 = Math.hypot(dx + 9, dz + 7);
                    double d2 = Math.hypot(dx - 9, dz - 7);
                    double d3 = Math.hypot(dx + 8, dz - 9);
                    index = (int) Math.floor(Math.min(d1, Math.min(d2, d3)) / 2.2) + twist;
                } // three orbiting rings
                case 21 -> index = (int) Math.floor((Math.sin(x * 0.23 + Math.cos(z * 0.31) * 2.0)
                        + Math.cos(z * 0.24 + Math.sin(x * 0.27) * 2.0) + 2.0) * 4.0) + twist;
                case 22 -> {
                    int quadrant = (dx >= 0 ? 1 : 0) + (dz >= 0 ? 2 : 0);
                    int local = Math.floorMod((ax * (quadrant + 2) + az * (5 - quadrant)) / 3, colors.size());
                    index = local + quadrant * 2 + twist;
                } // asymmetric four-quadrant weave
                case 23 -> {
                    int cell = round >= 20 ? 2 : 3;
                    int gx = x / cell, gz = z / cell;
                    index = gx * gx + gz * 3 + gx * gz * 2 + (gx ^ gz) + twist;
                }
                case 24 -> {
                    double angle = Math.atan2(dz, dx);
                    double radius = Math.hypot(dx, dz);
                    index = (int) Math.floor((angle * 5.0 + Math.sin(radius * 0.42) * 4.0
                            + Math.cos(angle * 7.0) * 2.0) * 1.7) + twist;
                } // twisted radial lattice
                case 25 -> {
                    int cell = 2;
                    int gx = x / cell, gz = z / cell;
                    index = gx * 13 + gz * 7 + (gx * gz) % 13 + (gx % 3 == gz % 3 ? 5 : 0) + twist;
                }
                case 26 -> {
                    int wave = (int) Math.floor((Math.sin((x + z) * 0.28) + Math.sin((x - z) * 0.22)
                            + Math.cos(x * 0.18) + 3.0) * 3.2);
                    index = wave + ((x / 6 + z / 4) % 3) + twist;
                } // crossing wavefronts
                case 27 -> {
                    int cell = 2;
                    int gx = x / cell, gz = z / cell;
                    int hash = Math.floorMod(gx * 73 + gz * 151 + gx * gz * 19, 23);
                    index = hash + ((gx + gz) % 2 == 0 ? twist : -twist);
                } // pseudo-random spatial mosaic
                case 28 -> {
                    int spokes = Math.floorMod((int) Math.floor(Math.atan2(dz, dx) * 12 / Math.PI), 24);
                    int rings = (int) Math.floor(Math.hypot(dx, dz) / 2.0);
                    index = spokes + rings * 3 + (spokes * rings) % 7 + twist;
                }
                case 29 -> {
                    int cell = 2;
                    int gx = x / cell, gz = z / cell;
                    index = gx * 5 + gz * 9 + (gx % 4) * (gz % 5) * 3
                            + ((gx + gz) % 3 == 0 ? 11 : 0) + twist;
                } // broken diagonal checker
                case 30 -> {
                    int edge = Math.min(Math.min(x, width - 1 - x), Math.min(z, depth - 1 - z));
                    int spiral = (int) Math.floor(Math.atan2(dz, dx) * 6 + Math.hypot(dx, dz) / 1.7);
                    index = edge * 3 + spiral + twist;
                } // inward spiral maze
                case 31 -> {
                    int gx = x / 2, gz = z / 2;
                    index = Math.floorMod(gx * 11 - gz * 7 + (gx * gz) % 17 + twist, 31);
                } // offset diagonal micro-checker
                case 32 -> {
                    int ringA = (int) Math.floor(Math.hypot(dx + 8, dz - 7));
                    int ringB = (int) Math.floor(Math.hypot(dx - 8, dz + 7));
                    index = Math.min(ringA, ringB) + Math.floorMod(x * z, 9) + twist;
                } // twin broken rings
                case 33 -> {
                    int cell = round >= 20 ? 1 : 2;
                    int gx = x / cell, gz = z / cell;
                    index = gx * 19 + gz * 13 + (gx * gz * 5) % 23 + ((gx + 2 * gz) % 4) * 3 + twist;
                } // dense offset pixel weave
                case 34 -> {
                    double angle = Math.atan2(dz, dx);
                    double radius = Math.hypot(dx, dz);
                    index = (int) Math.floor(Math.sin(angle * 9 + radius * 0.31) * 9
                            + Math.cos(angle * 5 - radius * 0.23) * 7) + twist;
                } // interference rosette
                case 35 -> {
                    int stripe = Math.floorMod(x * 5 + z * 3 + (x * z) / 5, 19);
                    index = stripe + ((x / 3 + z / 2) % 2 == 0 ? 7 : -7) + twist;
                } // broken crosshatch
                case 36 -> {
                    int gx = x / 2, gz = z / 2;
                    int diagonalA = Math.floorMod(gx + gz * 2, 11);
                    int diagonalB = Math.floorMod(gx * 3 - gz, 13);
                    index = diagonalA * 2 + diagonalB + ((gx ^ gz) % 5) * 3 + twist;
                } // interleaved diagonal lattice
                case 37 -> {
                    int cell = 2;
                    int gx = x / cell, gz = z / cell;
                    int checker = ((gx + gz) % 2 == 0) ? 1 : -1;
                    index = gx * 7 + gz * 17 + checker * ((gx * gz) % 11) + twist;
                } // warped checker maze
                case 38 -> {
                    int cell = 1;
                    int gx = x / cell, gz = z / cell;
                    index = gx * 23 + gz * 29 + (gx * gz) % 31 + ((gx ^ (gz * 3)) % 7) * 5 + twist;
                } // maximum-density fractured mosaic
                case 39 -> {
                    int gx = x / 3, gz = z / 3;
                    index = gx * 7 + gz * 11 + (gx % 3 - gz % 3) * 4 + ((gx + gz) % 2) * 5 + twist;
                } // interlocking brick maze
                case 40 -> {
                    double angle = Math.atan2(dz, dx);
                    double radius = Math.hypot(dx, dz);
                    index = (int) Math.floor((Math.sin(angle * 6.0 + radius * 0.18) + 1.0) * 3.5 + radius / 4.0 + twist);
                } // six-petal radial bloom
                case 41 -> {
                    int lane = Math.floorMod(x * 2 + z * 3, 16);
                    index = (lane < 8 ? lane : 15 - lane) + twist;
                } // mirrored zig-zag ribbons
                case 42 -> {
                    int wave = (int) Math.floor((Math.sin(x * 0.35) + Math.cos(z * 0.35)
                            + Math.sin((x + z) * 0.18) + 3.0) * 3.0);
                    index = wave + ((x / 4) % 2 == 0 ? z / 3 : -z / 3) + twist;
                } // crossing wavefronts
                case 43 -> {
                    int gx = x / 2, gz = z / 2;
                    int hash = Math.floorMod(gx * 43 + gz * 71 + gx * gz * 13, 97);
                    index = hash + ((gx + gz) % 2 == 0 ? 0 : colors.size() / 2) + twist;
                } // fractured colour islands
                case 44 -> {
                    int gx = x / 4, gz = z / 4;
                    index = (gx * 3 + gz * 5 + ((gx + gz) % 2) * 7) + twist;
                } // chunky offset checker blocks
                case 45 -> {
                    int quadrant = (dx >= 0 ? 1 : 0) + (dz >= 0 ? 2 : 0);
                    int localX = Math.floorMod(ax + quadrant * 3, 12);
                    int localZ = Math.floorMod(az + quadrant * 5, 12);
                    index = (localX / 2 + localZ / 2 + quadrant * 3) + twist;
                } // four rotating colour quadrants
                case 46 -> {
                    int diamond = Math.abs(dx) + Math.abs(dz);
                    index = diamond / 2 + Math.floorMod(dx - dz, 5) * 2 + twist;
                } // layered diamond lattice
                case 47 -> {
                    int lane = Math.floorMod(x + z * 2, 18);
                    index = (lane < 9 ? lane : 17 - lane) + (z / 5) * 2 + twist;
                } // folded zig-zag ribbons
                case 48 -> {
                    double angle = Math.atan2(dz, dx);
                    int spoke = Math.floorMod((int) Math.floor(angle * 16.0 / (Math.PI * 2.0)), 16);
                    int radius = (int) Math.floor(Math.hypot(dx, dz) / 3.0);
                    index = spoke * 2 + radius + twist;
                } // sixteen radial spokes
                case 49 -> {
                    int gx = x / 5, gz = z / 5;
                    int edge = Math.min(Math.min(x % 5, 4 - x % 5), Math.min(z % 5, 4 - z % 5));
                    index = gx * 7 + gz * 11 + (edge == 0 ? 0 : 5) + twist;
                } // framed square mosaic cells
                case 50 -> {
                    double waveA = Math.sin((x + z) * 0.22);
                    double waveB = Math.sin((x - z) * 0.31);
                    index = (int) Math.floor((waveA + waveB + 2.0) * 5.0) + (x / 6) + twist;
                } // crossing diagonal wave bands
                case 51 -> {
                    int gx = x / 3, gz = z / 3;
                    int corridor = Math.floorMod(gx * 7 + gz * 11 + (gx * gz) % 9, 13);
                    index = corridor + ((gx + gz) % 2 == 0 ? 0 : colors.size() / 2) + twist;
                } // winding maze corridors
                case 52 -> {
                    int triangle = Math.floorMod(x + 2 * z, 12);
                    index = (triangle < 6 ? triangle : 11 - triangle) + (x / 4) * 2 + twist;
                } // repeating triangular facets
                case 53 -> {
                    int radius = (int) Math.floor(Math.hypot(dx, dz));
                    index = radius / 2 + (radius / 5) * 3 + twist;
                } // bold bullseye target rings
                case 54 -> {
                    int diagonalA = Math.floorMod(x + z, 10);
                    int diagonalB = Math.floorMod(x - z, 10);
                    index = diagonalA + diagonalB * 2 + twist;
                } // interlocking diagonal crosshatch
                case 55 -> {
                    double angle = Math.atan2(dz, dx);
                    double radius = Math.hypot(dx, dz);
                    index = (int) Math.floor((Math.sin(angle * 8.0) * 4.0
                            + Math.cos(angle * 5.0) * 3.0 + radius * 0.35) * 2.0) + twist;
                } // eight-point starburst
                case 56 -> {
                    int band = Math.floorMod(z + Math.abs(dx), 16);
                    index = (band < 8 ? band : 15 - band) * 2 + (dx < 0 ? 4 : 0) + twist;
                } // broad mirrored chevrons
                case 57 -> {
                    int outer = Math.max(ax, az);
                    int inner = Math.max(Math.abs(dx + 7), Math.abs(dz - 6));
                    index = (outer / 4) * 3 + (inner / 3) * 2 + twist;
                } // offset nested square frames
                case 58 -> {
                    double angle = Math.atan2(dz, dx);
                    int blade = Math.floorMod((int) Math.floor((angle + Math.PI) * 6.0 / (Math.PI * 2.0)), 6);
                    int radius = (int) Math.floor(Math.hypot(dx, dz) / 5.0);
                    index = blade * 3 + radius * 2 + twist;
                } // six broad pinwheel blades
                case 59 -> {
                    double wave = Math.sin(x * 0.16 + Math.sin(z * 0.11) * 2.2);
                    index = (int) Math.floor((wave + 1.0) * 5.0) + (z / 8) * 2 + twist;
                } // wide horizontal flowing rivers
                case 60 -> {
                    double wave = Math.cos(z * 0.17 + Math.sin(x * 0.12) * 2.0);
                    index = (int) Math.floor((wave + 1.0) * 5.0) + (x / 8) * 2 + twist;
                } // wide vertical flowing ribbons
                case 61 -> {
                    int diamond = Math.max(Math.abs(dx), Math.abs(dz)) + Math.min(ax, az);
                    index = (diamond / 4) * 3 + Math.floorMod((dx + dz) / 5, 4) * 2 + twist;
                } // oversized interlocking diamonds
                case 62 -> {
                    double a = Math.hypot(dx + width / 4.0, dz + depth / 4.0);
                    double b = Math.hypot(dx - width / 4.0, dz - depth / 4.0);
                    double c = Math.hypot(dx + width / 4.0, dz - depth / 4.0);
                    double d = Math.hypot(dx - width / 4.0, dz + depth / 4.0);
                    index = (int) Math.floor(Math.min(Math.min(a, b), Math.min(c, d)) / 3.5) + twist;
                } // four large corner targets
                case 63 -> {
                    int vertical = Math.floorMod(x + width / 2, 14);
                    int horizontal = Math.floorMod(z + depth / 2, 14);
                    boolean cross = vertical < 4 || horizontal < 4;
                    index = (cross ? 1 : 0) + (x / 7 + z / 7) * 2 + twist;
                } // repeating plus-sign lattice
                case 64 -> {
                    int edge = Math.min(Math.min(x, width - 1 - x), Math.min(z, depth - 1 - z));
                    int layer = edge / 3;
                    int spiral = Math.floorMod((int) Math.floor(Math.atan2(dz, dx) * 2.0
                            + Math.hypot(dx, dz) / 3.0), 8);
                    index = layer * 3 + spiral + twist;
                } // broad square spiral staircase
                case 65 -> {
                    double angle = Math.atan2(dz, dx);
                    double radius = Math.hypot(dx, dz);
                    double star = Math.abs(Math.cos(angle * 5.0));
                    index = (int) Math.floor((star * 8.0 + radius * 0.22) / 2.0) + twist;
                } // five-point starburst bands
                case 66 -> {
                    int cellX = x / 8, cellZ = z / 8;
                    int localX = x % 8, localZ = z % 8;
                    int corner = Math.min(Math.min(localX, 7 - localX), Math.min(localZ, 7 - localZ));
                    index = cellX * 5 + cellZ * 7 + (corner < 2 ? 0 : 6) + twist;
                } // large framed colour tiles
                case 67 -> {
                    int row = Math.floorDiv(z, 6);
                    int shiftedX = x + Math.floorMod(row, 2) * 3;
                    int cellX = Math.floorDiv(shiftedX, 6);
                    int localX = Math.floorMod(shiftedX, 6);
                    int localZ = Math.floorMod(z, 6);
                    int edge = Math.min(Math.min(localX, 5 - localX), Math.min(localZ, 5 - localZ));
                    index = cellX * 3 + row * 5 + (edge == 0 ? 0 : 7) + twist;
                } // oversized offset hex-like tile pattern
                default -> {
                    int roundLimit = getMatchRoundLimit();
                    int cell = round >= roundLimit ? 1 : round >= (int) Math.ceil(roundLimit * 0.8) ? 2 : 3;
                    int gx = x / cell, gz = z / cell;
                    index = gx * 17 + gz * 23 + gx * gz * 3 + ((gx ^ gz) % 5) * 7 + twist;
                } // dense interlocking micro-grid
            }
            DyeColor festiveColor = "xmas".equals(id) && pattern >= 32
                    ? getChristmasPatternColor(pattern, x, z, dx, dz) : null;
            DyeColor color = festiveColor != null
                    ? festiveColor : colors.get(Math.floorMod(index + offset, colors.size()));
            BlockState newState = BlockPartyColors.getConcrete(color).defaultBlockState();
            level.setBlock(pos, newState, 3);
            floorSnapshot.put(pos, newState);
            used.add(color);
        }
        return used;
    }

    /**
     * Six deterministic 40x40 Christmas pixel-art motifs. They use only concrete
     * colours already present in the Xmas palette, so every patterned tile remains
     * a normal playable BlockParty tile.
     */
    private DyeColor getChristmasPatternColor(int pattern, int x, int z, int dx, int dz) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        return switch (pattern) {
            case 32 -> { // Christmas tree, star, baubles and trunk
                if (az <= 2 && dz >= 13 && ax <= 2) yield DyeColor.BROWN;
                if (dz <= -16 && ax <= 2) yield DyeColor.YELLOW;
                int halfWidth = Math.max(1, (16 - dz) / 2);
                if (dz >= -14 && dz <= 13 && ax <= halfWidth) {
                    if ((ax == 0 && dz == -13) || (ax == 1 && dz == -12)
                            || (ax == 0 && dz == -5) || (ax == 2 && dz == 2)
                            || (ax == 1 && dz == 9)) yield DyeColor.YELLOW;
                    if ((x * 7 + z * 11) % 17 == 0) yield DyeColor.RED;
                    if ((x * 5 + z * 3) % 23 == 0) yield DyeColor.WHITE;
                    yield DyeColor.GREEN;
                }
                yield DyeColor.WHITE;
            }
            case 33 -> { // Candy-cane diagonal stripes with green edging
                if (ax >= 17 || az >= 17) yield DyeColor.GREEN;
                yield Math.floorMod(x + z, 6) < 3 ? DyeColor.RED : DyeColor.WHITE;
            }
            case 34 -> { // Large five-point star
                double angle = Math.atan2(dz, dx);
                double radius = Math.hypot(dx, dz);
                double boundary = 15.0 * (0.38 + 0.62 * Math.pow(
                        (1.0 + Math.cos(angle * 5.0)) / 2.0, 1.15));
                if (radius <= boundary) yield DyeColor.YELLOW;
                if (radius <= boundary + 2.0) yield DyeColor.WHITE;
                yield DyeColor.BLUE;
            }
            case 35 -> { // Snowflake with six arms and branching details
                boolean arm = ax <= 1 || az <= 1 || ax == az;
                boolean branch = (ax >= 4 && ax <= 12 && (ax + az) % 6 == 0
                        && (ax == az + 3 || az == ax + 3));
                if (arm || branch) yield DyeColor.WHITE;
                if (Math.max(ax, az) <= 15) yield DyeColor.LIGHT_BLUE;
                yield DyeColor.BLUE;
            }
            case 36 -> { // Repeating present boxes with ribbons and bows
                int lx = Math.floorMod(x, 10), lz = Math.floorMod(z, 10);
                if (lx == 0 || lx == 5 || lz == 0 || lz == 5) yield DyeColor.WHITE;
                if (lx == 4 || lz == 4 || (lx == 3 && lz == 3)) yield DyeColor.YELLOW;
                yield ((x / 10 + z / 10) % 2 == 0) ? DyeColor.RED : DyeColor.GREEN;
            }
            case 37 -> { // Wreath ring, berries and a golden bow
                double radius = Math.hypot(dx, dz);
                if (radius >= 10 && radius <= 15) {
                    if ((ax == 10 && az % 5 <= 1) || (az == 10 && ax % 5 <= 1))
                        yield DyeColor.RED;
                    yield DyeColor.GREEN;
                }
                if (az >= 13 && az <= 17 && ax <= (az - 12) / 2) yield DyeColor.YELLOW;
                if (radius < 8) yield DyeColor.WHITE;
                yield DyeColor.BLUE;
            }
            case 38 -> { // Santa hat with white brim and pom-pom
                if (dz <= -10 && ax <= 2) yield DyeColor.WHITE;
                if (dz >= -12 && dz <= 11 && ax <= (dz + 14) / 2) yield DyeColor.RED;
                if (Math.abs(dz - 12) <= 1 && ax <= 14) yield DyeColor.WHITE;
                yield DyeColor.BLUE;
            }
            case 39 -> { // Reindeer face, antlers, muzzle and bright nose
                boolean antler = (az >= 8 && az <= 17 && (ax == 5 || ax == 11))
                        || (az >= 12 && az <= 17 && (ax == 3 || ax == 13));
                if (antler) yield DyeColor.YELLOW;
                if (ax <= 13 && az <= 11) {
                    if ((ax == 6 || ax == 7) && az <= 2) yield DyeColor.BLACK;
                    if (ax <= 3 && az >= 5 && az <= 9) yield DyeColor.RED;
                    yield DyeColor.BROWN;
                }
                yield DyeColor.WHITE;
            }
            case 40 -> { // Gingerbread house with icing roof, windows and door
                if (dz <= -7 && dz >= -16 && ax <= (16 + dz) * 2 / 3) yield DyeColor.RED;
                if (dz <= -5 && dz >= -17 && (ax + dz + 17) % 4 == 0) yield DyeColor.WHITE;
                if (ax <= 12 && dz >= -4 && dz <= 14) {
                    if ((ax >= 7 && dz <= 2) || (ax <= 2 && dz >= 5 && dz <= 9))
                        yield DyeColor.LIGHT_BLUE;
                    if (ax <= 3 && dz >= 8) yield DyeColor.BROWN;
                    yield DyeColor.ORANGE;
                }
                yield DyeColor.GREEN;
            }
            case 41 -> { // Golden bells with red ribbons
                double bellRadius = Math.hypot(ax, dz + 2);
                if (bellRadius <= 12 && dz >= -8 && dz <= 13) {
                    if (Math.floorMod(ax + dz, 7) == 0) yield DyeColor.RED;
                    if (dz >= 7 && ax <= 2) yield DyeColor.RED;
                    yield DyeColor.YELLOW;
                }
                if (az >= 13 && az <= 16 && ax <= 5) yield DyeColor.RED;
                yield DyeColor.BLUE;
            }
            case 42 -> { // Ornament baubles with caps and decorative highlights
                double ornamentA = Math.hypot(dx + 10, dz);
                double ornamentB = Math.hypot(dx, dz);
                double ornamentC = Math.hypot(dx - 10, dz);
                double nearest = Math.min(ornamentA, Math.min(ornamentB, ornamentC));
                if (nearest <= 7) {
                    if (nearest >= 6) yield DyeColor.YELLOW;
                    if ((ax + az) % 7 == 0) yield DyeColor.WHITE;
                    yield ornamentA <= ornamentB && ornamentA <= ornamentC ? DyeColor.RED
                            : ornamentB <= ornamentC ? DyeColor.GREEN : DyeColor.LIGHT_BLUE;
                }
                if (az >= 8 && az <= 14 && ax % 10 <= 1) yield DyeColor.YELLOW;
                yield DyeColor.BLUE;
            }
            case 43 -> { // Sleigh silhouette with runners and gift cargo
                if (dz >= 7 && dz <= 11 && ax <= 15) yield DyeColor.RED;
                if (dz >= 12 && dz <= 14 && ax <= 16) yield DyeColor.YELLOW;
                if (dz >= -5 && dz <= 6 && ax <= 11) {
                    if (Math.floorMod(ax + dz, 6) <= 1) yield DyeColor.WHITE;
                    yield DyeColor.RED;
                }
                if (dz >= 0 && dz <= 5 && ax >= 4 && ax <= 9) yield DyeColor.GREEN;
                yield DyeColor.BLUE;
            }
            case 44 -> { // Holly sprig with red berries and branching leaves
                boolean stem = ax <= 1 && az <= 15;
                boolean leaf = (az >= 4 && az <= 15 && ax <= (az - 2) * 2
                        && Math.floorMod(ax + az, 4) != 0);
                if (stem) yield DyeColor.YELLOW;
                if (leaf) yield DyeColor.GREEN;
                if (Math.hypot(dx - 4, dz + 4) <= 2 || Math.hypot(dx + 4, dz - 4) <= 2)
                    yield DyeColor.RED;
                yield DyeColor.WHITE;
            }
            case 45 -> { // Snowman with hat, scarf, buttons and carrot nose
                double body = Math.hypot(dx, dz - 5);
                double head = Math.hypot(dx, dz + 8);
                if (head <= 7 || body <= 11) {
                    if (dz <= -14 && ax <= 6) yield DyeColor.BLACK;
                    if (dz >= -3 && dz <= 0 && ax <= 7) yield DyeColor.RED;
                    if (ax == 0 && dz >= -10 && dz <= -7) yield DyeColor.ORANGE;
                    if ((ax == 3 && dz >= -10 && dz <= -7) || (ax == 4 && dz >= 2 && dz <= 5))
                        yield DyeColor.BLACK;
                    yield DyeColor.WHITE;
                }
                yield DyeColor.LIGHT_BLUE;
            }
            case 46 -> { // Ornament garland
                double left = Math.hypot(dx + 10, dz + 1);
                double centre = Math.hypot(dx, dz - 3);
                double right = Math.hypot(dx - 10, dz + 1);
                double nearest = Math.min(left, Math.min(centre, right));
                if (az >= 10 && az <= 17 && ax <= 1) yield DyeColor.GREEN;
                if (nearest <= 7) {
                    if (nearest >= 6) yield DyeColor.YELLOW;
                    if (Math.floorMod(x + z, 9) == 0) yield DyeColor.WHITE;
                    yield left <= centre && left <= right ? DyeColor.RED
                            : centre <= right ? DyeColor.LIGHT_BLUE : DyeColor.GREEN;
                }
                yield DyeColor.BLUE;
            }
            case 47 -> { // Wrapped present with ribbon
                int lx = Math.floorMod(x, 18), lz = Math.floorMod(z, 18);
                if (lx <= 1 || lx >= 16 || lz <= 1 || lz >= 16) yield DyeColor.GREEN;
                if ((lx >= 8 && lx <= 9) || (lz >= 8 && lz <= 9)) yield DyeColor.YELLOW;
                if ((lx == 7 || lx == 10) && (lz <= 5 || lz >= 12)) yield DyeColor.WHITE;
                yield DyeColor.RED;
            }
            case 48 -> { // Eight-point icy star
                boolean ray = ax <= 1 || az <= 1 || Math.abs(ax - az) <= 1;
                if (ray && Math.max(ax, az) <= 15) yield DyeColor.WHITE;
                if (Math.max(ax, az) <= 17) yield DyeColor.LIGHT_BLUE;
                yield DyeColor.BLUE;
            }
            case 49 -> { // Candy-cane spiral
                double radius = Math.hypot(dx, dz);
                double angle = Math.atan2(dz, dx);
                int stripe = (int) Math.floor(radius + angle * 3.5);
                if (radius <= 15) yield Math.floorMod(stripe, 8) < 4 ? DyeColor.RED : DyeColor.WHITE;
                yield DyeColor.GREEN;
            }
            case 50 -> { // Festive wreath with berries and golden ribbon
                double radius = Math.hypot(dx, dz);
                if (radius >= 9 && radius <= 15) {
                    if (Math.floorMod(x * 3 + z * 5, 13) == 0) yield DyeColor.RED;
                    if (ax <= 1 && dz <= -11) yield DyeColor.YELLOW;
                    yield DyeColor.GREEN;
                }
                if (radius < 7) yield DyeColor.WHITE;
                if (az >= 15 && ax <= 4) yield DyeColor.YELLOW;
                yield DyeColor.BLUE;
            }
            default -> null;
        };
    }

    /**
     * Memory Mode must tell every dancer which colour to memorize. Put a named
     * concrete block in the selected centre hotbar slot and announce the same
     * target in chat and the action bar for the entire five-second reveal.
     */
    private void showMemoryTargetToPlayers(MinecraftServer server) {
        if (targetColor == null) return;
        ItemStack targetBlock = new ItemStack(BlockPartyColors.getConcrete(targetColor));
        targetBlock.set(DataComponents.CUSTOM_NAME, Component.literal(
                "MÅLFARGE: " + BlockPartyColors.displayName(targetColor).toUpperCase(Locale.ROOT))
                .withStyle(getTargetChatFormatting(targetColor)));
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) continue;
            player.getInventory().setItem(TARGET_BLOCK_SLOT, targetBlock.copy());
            player.getInventory().selected = TARGET_BLOCK_SLOT;
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(TARGET_BLOCK_SLOT));
            sendSystemMessage(player, Component.literal("HUSK DENNE FARGEN: ")
                    .withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(BlockPartyColors.displayName(targetColor).toUpperCase(Locale.ROOT))
                            .withStyle(getTargetChatFormatting(targetColor))));
        }
    }

    /** Remove the temporary memory hint item as soon as all floor tiles turn grey. */
    private void clearMemoryTargetItems(MinecraftServer server) {
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) continue;
            ItemStack held = player.getInventory().getItem(TARGET_BLOCK_SLOT);
            Component name = held.get(DataComponents.CUSTOM_NAME);
            if (name != null && name.getString().startsWith("MÅLFARGE: ")) {
                player.getInventory().setItem(TARGET_BLOCK_SLOT, ItemStack.EMPTY);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
            }
        }
    }

    private static ChatFormatting getTargetChatFormatting(DyeColor color) {
        return switch (color) {
            case WHITE -> ChatFormatting.WHITE;
            case ORANGE, BROWN -> ChatFormatting.GOLD;
            case MAGENTA, PINK, PURPLE -> ChatFormatting.LIGHT_PURPLE;
            case LIGHT_BLUE, CYAN -> ChatFormatting.AQUA;
            case YELLOW -> ChatFormatting.YELLOW;
            case LIME, GREEN -> ChatFormatting.GREEN;
            case GRAY, BLACK -> ChatFormatting.DARK_GRAY;
            case LIGHT_GRAY -> ChatFormatting.GRAY;
            case BLUE -> ChatFormatting.BLUE;
            case RED -> ChatFormatting.RED;
        };
    }

    private boolean isExpectedColorItem(ItemStack stack, DyeColor color) {
        if (stack == null || stack.isEmpty() || color == null
                || stack.getItem() != BlockPartyColors.getConcrete(color).asItem()) return false;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && BlockPartyColors.displayName(color).equals(name.getString());
    }

    private void ensureColorChaosTargetItems(ServerPlayer player, DyeColor displayedColor) {
        if (displayedColor == null || secondaryTargetColor == null || gameMode == GameMode.HARDCORE) return;
        boolean changed = false;
        if (!isExpectedColorItem(player.getInventory().getItem(COLOR_CHAOS_LEFT_SLOT), displayedColor)) {
            ItemStack first = new ItemStack(BlockPartyColors.getConcrete(displayedColor));
            first.set(DataComponents.CUSTOM_NAME, Component.literal(BlockPartyColors.displayName(displayedColor))
                    .withStyle(ChatFormatting.WHITE));
            player.getInventory().setItem(COLOR_CHAOS_LEFT_SLOT, first);
            changed = true;
        }
        if (!isExpectedColorItem(player.getInventory().getItem(COLOR_CHAOS_RIGHT_SLOT), secondaryTargetColor)) {
            ItemStack second = new ItemStack(BlockPartyColors.getConcrete(secondaryTargetColor));
            second.set(DataComponents.CUSTOM_NAME, Component.literal(BlockPartyColors.displayName(secondaryTargetColor))
                    .withStyle(ChatFormatting.WHITE));
            player.getInventory().setItem(COLOR_CHAOS_RIGHT_SLOT, second);
            changed = true;
        }
        if (!player.getInventory().getItem(TARGET_BLOCK_SLOT).isEmpty()) {
            player.getInventory().setItem(TARGET_BLOCK_SLOT, ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
    }

    private void setTargetColorItem(ServerPlayer player, DyeColor displayedColor) {
        if (displayedColor == null || gameMode == GameMode.HARDCORE) return;
        if (secondaryTargetColor != null) {
            ItemStack first = new ItemStack(BlockPartyColors.getConcrete(displayedColor));
            first.set(DataComponents.CUSTOM_NAME, Component.literal(BlockPartyColors.displayName(displayedColor)).withStyle(ChatFormatting.WHITE));
            ItemStack second = new ItemStack(BlockPartyColors.getConcrete(secondaryTargetColor));
            second.set(DataComponents.CUSTOM_NAME, Component.literal(BlockPartyColors.displayName(secondaryTargetColor)).withStyle(ChatFormatting.WHITE));
            player.getInventory().setItem(COLOR_CHAOS_LEFT_SLOT, first);
            player.getInventory().setItem(TARGET_BLOCK_SLOT, ItemStack.EMPTY);
            player.getInventory().setItem(COLOR_CHAOS_RIGHT_SLOT, second);
            player.getInventory().selected = COLOR_CHAOS_LEFT_SLOT;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(COLOR_CHAOS_LEFT_SLOT));
        } else {
            player.getInventory().setItem(COLOR_CHAOS_LEFT_SLOT, ItemStack.EMPTY);
            player.getInventory().setItem(COLOR_CHAOS_RIGHT_SLOT, ItemStack.EMPTY);
            ItemStack targetBlock = new ItemStack(BlockPartyColors.getConcrete(displayedColor));
            targetBlock.set(DataComponents.CUSTOM_NAME, Component.literal(BlockPartyColors.displayName(displayedColor)).withStyle(ChatFormatting.WHITE));
            player.getInventory().setItem(TARGET_BLOCK_SLOT, targetBlock);
            player.getInventory().selected = TARGET_BLOCK_SLOT;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(TARGET_BLOCK_SLOT));
        }
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private void updateTargetItems(MinecraftServer server) {
        if (targetColor == null) return;
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            InventorySnapshot snapshot = originalHeldItems.get(uuid);
            if (player == null || snapshot == null) continue;
            if (gameMode == GameMode.HARDCORE || activeRoundEvent == RoundEvent.COLOR_HUNT) {
                player.getInventory().setItem(COLOR_CHAOS_LEFT_SLOT, ItemStack.EMPTY);
                player.getInventory().setItem(TARGET_BLOCK_SLOT, ItemStack.EMPTY);
                player.getInventory().setItem(COLOR_CHAOS_RIGHT_SLOT, ItemStack.EMPTY);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                continue;
            }
            DyeColor displayedColor = fakeDisplayedColors.getOrDefault(uuid, targetColor);
            setTargetColorItem(player, displayedColor);
        }
    }

    /** A named target concrete block is a protected match item, not a throwable item. */
    public static boolean isTargetColorBlock(ItemStack stack) {
        if (stack == null || stack.isEmpty()
                || !BlockPartyColors.isConcrete(net.minecraft.world.level.block.Block.byItem(stack.getItem()).defaultBlockState())) return false;
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name == null) return false;
        for (DyeColor color : DyeColor.values()) {
            if (BlockPartyColors.displayName(color).equals(name.getString())) return true;
        }
        return false;
    }

    /** Restore a tossed target block to its dedicated centre hotbar slot, never the first free slot. */
    public void restoreTossedTargetBlock(ServerPlayer player, ItemStack stack) {
        if (targetColor == null || !players.contains(player.getUUID())
                || activeRoundEvent == RoundEvent.COLOR_HUNT) return;
        DyeColor displayedColor = fakeDisplayedColors.getOrDefault(player.getUUID(), targetColor);
        setTargetColorItem(player, displayedColor);
    }

    /** Reads original tile colours in Memory Mode even after the visible floor turns gray. */
    private DyeColor getGameplayFloorColor(BlockPos pos) {
        if (gameMode == GameMode.MEMORY) {
            BlockState remembered = floorSnapshot.get(pos);
            if (remembered != null) return BlockPartyColors.getColor(remembered);
        }
        return level == null ? null : BlockPartyColors.getColor(level.getBlockState(pos));
    }

    /**
     * Checks the player's full horizontal collision footprint, not just the block
     * containing their feet. A dancer standing on the edge of a correct tile still
     * overlaps that tile even when blockPosition() points at the neighbouring block.
     */
    private BlockPos findTargetTileUnderPlayer(ServerPlayer player) {
        if (player == null || targetColor == null || pos1 == null || level == null
                || player.serverLevel() != level) return null;
        AABB bounds = player.getBoundingBox();
        if (bounds.minY < pos1.getY() + 0.55D || bounds.minY > pos1.getY() + 2.5D) return null;
        int minX = (int) Math.floor(bounds.minX + 1.0E-5D);
        int maxX = (int) Math.floor(bounds.maxX - 1.0E-5D);
        int minZ = (int) Math.floor(bounds.minZ + 1.0E-5D);
        int maxZ = (int) Math.floor(bounds.maxZ - 1.0E-5D);
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos tile = new BlockPos(x, pos1.getY(), z);
                if (infectedFloorBlocks.contains(tile)) continue;
                DyeColor tileColor = getGameplayFloorColor(tile);
                if (tileColor == targetColor || (secondaryTargetColor != null && tileColor == secondaryTargetColor)) return tile;
            }
        }
        return null;
    }

    private void rememberTargetContacts(MinecraftServer server) {
        for (UUID uuid : alive) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            BlockPos tile = findTargetTileUnderPlayer(player);
            if (tile != null) {
                lastTargetContactPos.put(uuid, tile.immutable());
                lastTargetContactTick.put(uuid, (long) scoreboardTick);
            }
        }
    }

    private void recordTargetContacts(MinecraftServer server) {
        rememberTargetContacts(server);
    }

    private boolean isStandingOnTargetTile(ServerPlayer player) {
        return findTargetTileUnderPlayer(player) != null;
    }

    private void resolveRound() {
        pendingEliminations.clear();
        // A rehearsal has no physical dancers to eliminate. Keep its virtual survivor
        // alive so the normal FALL/round-transition pipeline can run to completion.
        if (debugMode) {
            playSound(ModSounds.ROUND_END, SoundSource.PLAYERS, 0.65F, 1.0F);
            removeActiveBeacon();
            clearActivePowerUps(level.getServer());
            for (Map.Entry<BlockPos, BlockState> entry : floorSnapshot.entrySet()) {
                DyeColor color = BlockPartyColors.getColor(entry.getValue());
                if (infectedFloorBlocks.contains(entry.getKey())
                        || (color != targetColor && (secondaryTargetColor == null || color != secondaryTargetColor))) {
                    level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), 3);
                }
            }
            infectedFloorBlocks.clear();
            pendingTntRainBombs.clear();
            pauseMusic();
            phase = Phase.FALL;
            timerTicks = getFallDurationTicks();
            broadcastActionBar(Component.literal("✖ STOP! ✖").withStyle(ChatFormatting.RED));
            return;
        }
        for (UUID uuid : alive) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player == null) {
                pendingEliminations.add(uuid);
                continue;
            }
            BlockPos tile = findTargetTileUnderPlayer(player);
            boolean onTargetNow = tile != null;
            long lastContact = lastTargetContactTick.getOrDefault(uuid, Long.MIN_VALUE);
            BlockPos lastTile = lastTargetContactPos.get(uuid);
            boolean tickOrderGrace = !onTargetNow && lastTile != null
                    && scoreboardTick - lastContact <= 5
                    && player.getBoundingBox().inflate(0.12D, 0.0D, 0.12D)
                            .intersects(new AABB(lastTile.getX(), pos1.getY(), lastTile.getZ(),
                                    lastTile.getX() + 1.0D, pos1.getY() + 1.15D, lastTile.getZ() + 1.0D))
                    && player.getY() >= pos1.getY() + 0.55
                    && player.getY() <= pos1.getY() + 2.5;
            if (!onTargetNow && !tickOrderGrace) pendingEliminations.add(uuid);
        }

        for (UUID uuid : alive) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) player.displayClientMessage(Component.empty(), true);
        }
        playSound(ModSounds.ROUND_END, SoundSource.PLAYERS, 0.65F, 1.0F);
        removeActiveBeacon();
        clearActivePowerUps(level.getServer());

        // Remove every tile except the announced color. The arena generator leaves a fall pit below.
        for (Map.Entry<BlockPos, BlockState> entry : floorSnapshot.entrySet()) {
            DyeColor color = BlockPartyColors.getColor(entry.getValue());
            if (infectedFloorBlocks.contains(entry.getKey())
                    || (color != targetColor && (secondaryTargetColor == null || color != secondaryTargetColor))) {
                level.setBlock(entry.getKey(), Blocks.AIR.defaultBlockState(), 3);
            }
        }
        infectedFloorBlocks.clear();
        pendingTntRainBombs.clear();
        pauseMusic();
        phase = Phase.FALL;
        timerTicks = getFallDurationTicks();
        broadcastActionBar(Component.literal("✖ ").withStyle(ChatFormatting.RED)
                .append(Component.literal("STOP!").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" ✖").withStyle(ChatFormatting.RED)));
    }

    private void eliminate(ServerPlayer player) {
        UUID uuid = player.getUUID();
        lastEliminatedPlayer = uuid;
        if (!alive.contains(uuid)) {
            pendingEliminations.remove(uuid);
            return;
        }
        // Lucky Landing protects against EVERY normal elimination route, not
        // only void/fall damage. This check must happen before clearPlayerRoundPowerUps,
        // because that cleanup consumes the stored one-use rescue.
        if (rescueWithLuckyLanding(player)) return;
        if (round == 1) AchievementManager.record(player, "first_round_elims", 1);
        clearPlayerRoundPowerUps(player);
        restoreCottonPickerView(player);
        player.removeEffect(MobEffects.DARKNESS);
        alive.remove(uuid);
        pendingEliminations.remove(uuid);
        if (alive.size() == 2) {
            broadcast(Component.literal("BARE 2 DANSERE IGJEN!")
                    .withStyle(ChatFormatting.YELLOW));
        }
        // Cosmetic lightning strikes at the hole in the floor; visual-only prevents damage/fire to others.
        if (level != null) {
            LightningBolt bolt = new LightningBolt(EntityType.LIGHTNING_BOLT, level);
            bolt.setVisualOnly(true);
            bolt.setPos(player.getX(), pos1.getY() + 0.15, player.getZ());
            level.addFreshEntity(bolt);
        }
        PlayerStatsManager.PlayerRecord playerRecord = PlayerStatsManager.getRecord(uuid);
        ChatFormatting rankColor = PlayerStatsManager.getRankColor(
                PlayerStatsManager.getRank(playerRecord.points()));
        String eliminationMessage = ELIMINATION_MESSAGES.get(random.nextInt(ELIMINATION_MESSAGES.size()));
        // broadcast() adds the standard BlockParty prefix automatically.
        Component formattedElimination = Component.literal(player.getName().getString()).withStyle(rankColor)
                .append(Component.literal(" 🢂 ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(eliminationMessage).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        broadcast(formattedElimination);
        PlayerStatsManager.breakStreak(level.getServer(), uuid);
        // Eliminated players must have an entirely empty inventory until the match
        // ends. In particular, never restore their pre-match selected item here: it
        // could be a Nether Star or Redstone Dust and expose lobby controls mid-match.
        player.getInventory().clearContent();
        player.inventoryMenu.broadcastChanges();
        // Eliminated players stay in Adventure mode, but are free to walk around the
        // spectator houses. Only teleport once on elimination; never snap them back.
        eliminatedPlayers.add(uuid);
        player.setNoGravity(false);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.BLINDNESS);
        player.getAbilities().flying = false;
        player.getAbilities().mayfly = false;
        player.onUpdateAbilities();
        player.setGameMode(GameType.ADVENTURE);
        teleportToSpectatorWalkway(player);
        player.setNoGravity(false);
        player.setDeltaMovement(0.0, 0.0, 0.0);
        player.fallDistance = 0.0F;
        sendSystemMessage(player, Component.literal("Du er nå en spectator!")
                .withStyle(ChatFormatting.AQUA));
        playSound(ModSounds.ELIMINATION, SoundSource.PLAYERS, 0.55F, 1.0F);
    }

    private void finishRound() {
        // Match score still tracks rounds survived. Permanent progression points use
        // a separate reward: one per round in Classic/Memory, two in Hardcore,
        // plus a milestone bonus every fifth round.
        int pointsPerRound = gameMode == GameMode.HARDCORE ? 2 : 1;
        boolean milestoneRound = round % 5 == 0;
        // Every survived round grants the ordinary reward; milestone rounds add a bonus on top.
        int milestoneBonus = milestoneRound ? round * pointsPerRound : 0;
        int permanentReward = pointsPerRound + milestoneBonus;
        for (UUID uuid : alive) {
            points.merge(uuid, 1, Integer::sum);
            int actualReward = permanentReward * (PlayerStatsManager.isDoubleXpEnabled() ? 2 : 1);
            matchProgressionPoints.merge(uuid, actualReward, Integer::sum);
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) {
                int displayedBonus = (milestoneRound ? milestoneBonus : pointsPerRound)
                        * (PlayerStatsManager.isDoubleXpEnabled() ? 2 : 1);
                String rewardText = "+" + displayedBonus + " poeng";
                Component pointNotice = Component.literal(rewardText).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
                player.sendSystemMessage(blockPartyPrefix().append(pointNotice));
                PlayerStatsManager.recordRoundSurvived(level.getServer(), player, round, permanentReward);
                AchievementManager.record(player, "rounds", 1);
                DailyChallengeManager.recordRound(level.getServer(), player);
            }
        }
        clearActivePowerUps(level.getServer());
        // Lucky Landing must survive the FALL phase so it can rescue a player who drops
        // below the arena. Any unused rescue expires once that fall window has resolved.
        luckyLanding.clear();
        removeActiveBeacon();

        // Restore the next floor right away, then show WAITING FOR COLOR for one second.

        refreshLobbyDisplays();

        if (alive.isEmpty()) {
            declareWinner();
        } else if (soloMode) {
            if (round >= getMatchRoundLimit()) declareWinner();
            else beginRound(level.getServer());
        } else if (alive.size() <= 1 || round >= getMatchRoundLimit()) {
            declareWinner();
        } else {
            beginRound(level.getServer());
        }
        updateScoreboard(level.getServer());
    }

    private void broadcastNowPlaying(Track track) {
        if (level == null || track == null) return;
        String title = track.name();
        String artist = track.artist();

        // Green rules on both sides, with unformatted gaps around the heading.
        // Explicitly disable strikethrough on the heading so no line crosses its letters.
        final int topStrokesPerSide = 15;
        final int dividerWidthPixels = topStrokesPerSide * 8 + 8 + minecraftTextWidth("NÅ SPILLES");
        final int bottomStrokes = 49;
        Component heading = Component.literal(" ".repeat(topStrokesPerSide))
                .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH)
                .append(Component.literal(" ").withStyle(ChatFormatting.GREEN))
                .append(Component.literal("NÅ SPILLES")
                        .withStyle(style -> style.withColor(ChatFormatting.WHITE)
                                .withBold(true).withStrikethrough(false)))
                .append(Component.literal(" ").withStyle(ChatFormatting.GREEN))
                .append(Component.literal(" ".repeat(topStrokesPerSide))
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH));
        Component bottom = Component.literal(" ".repeat(bottomStrokes))
                .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH);
        Component songTitle = MusicTrackManager.displayNameComponent(title)
                .copy().withStyle(style -> style.withColor(ChatFormatting.AQUA).withBold(false).withItalic(false));
        Component artistLine = Component.literal(artist).withStyle(ChatFormatting.GRAY);

        for (UUID uuid : players) {
            ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(uuid);
            if (viewer == null) continue;
            viewer.sendSystemMessage(Component.empty());
            viewer.sendSystemMessage(heading);
            viewer.sendSystemMessage(Component.empty());
            viewer.sendSystemMessage(centerWithinDivider(songTitle, title, dividerWidthPixels));
            viewer.sendSystemMessage(centerWithinDivider(artistLine, artist, dividerWidthPixels));
            viewer.sendSystemMessage(Component.empty());
            viewer.sendSystemMessage(bottom);
            viewer.sendSystemMessage(Component.empty());
        }
    }

    private static Component centerWithinDivider(Component line, String plainText, int dividerWidthPixels) {
        int textWidth = minecraftTextWidth(plainText);
        int leftSpaces = Math.max(0, (dividerWidthPixels - textWidth) / 8);
        return Component.literal(" ".repeat(leftSpaces)).append(line);
    }

    /**
     * Centers legacy match-result announcements in the available chat width.
     * The Now Playing block uses its own compact left-anchored layout.
     */
    private static Component centerMatchResultLine(Component line, String plainText) {
        final int chatLineWidth = 320;
        int pixelWidth = minecraftTextWidth(plainText);
        int leftPaddingSpaces = Math.max(0, (chatLineWidth - pixelWidth) / 8);
        return Component.literal(" ".repeat(leftPaddingSpaces)).append(line);
    }

    private void declareWinner() {
        if (phase == Phase.FINISHING) return;
        if (debugMode) {
            stopMusic();
            colorRainCharges = 0;
            pendingColorRainBlocks.clear();
            clearActivePowerUps(level.getServer());
            removeActiveBeacon();
            restoreOriginalFloor();
            matchWinnerId = null;
            lastPodium.clear();
            lastPodiumPlayers.clear();
            broadcast(Component.literal("DEBUG MODE fullført: " + round + " runder testet. Ingen spillerstatistikk ble endret.")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
            phase = Phase.FINISHING;
            timerTicks = 120;
            return;
        }
        stopMusic();
        colorRainCharges = 0;
        pendingColorRainBlocks.clear();
        lastMatchDurationTicks = Math.max(0L, scoreboardTick - matchStartTick);
        playSound(ModSounds.VICTORY, SoundSource.PLAYERS, 1.0F, 1.0F);
        clearActivePowerUps(level.getServer());
        removeActiveBeacon();
        restoreOriginalFloor();

        ServerPlayer winner = null;
        if (alive.size() == 1) {
            UUID winnerId = alive.iterator().next();
            winner = level.getServer().getPlayerList().getPlayer(winnerId);
        } else if (alive.isEmpty() && lastEliminatedPlayer != null && players.size() >= MIN_PLAYERS) {
            // If the final two players fall in the same resolution window, the last processed fall wins.
            winner = level.getServer().getPlayerList().getPlayer(lastEliminatedPlayer);
        } else if (round >= getMatchRoundLimit() && !alive.isEmpty()) {
            winner = alive.stream().map(uuid -> level.getServer().getPlayerList().getPlayer(uuid))
                    .filter(java.util.Objects::nonNull)
                    .max(java.util.Comparator.comparingInt(player -> points.getOrDefault(player.getUUID(), 0)))
                    .orElse(null);
        }

        matchWinnerId = winner == null ? null : winner.getUUID();

        lastPodium.clear();
        lastPodiumPlayers.clear();
        UUID winnerUuid = winner == null ? null : winner.getUUID();
        List<UUID> podiumOrder = new ArrayList<>(players);
        podiumOrder.sort((first, second) -> {
            if (winnerUuid != null) {
                if (first.equals(winnerUuid)) return -1;
                if (second.equals(winnerUuid)) return 1;
            }
            int byRounds = Integer.compare(points.getOrDefault(second, 0), points.getOrDefault(first, 0));
            if (byRounds != 0) return byRounds;
            return Integer.compare(powerupsCollected.getOrDefault(second, 0),
                    powerupsCollected.getOrDefault(first, 0));
        });
        for (int i = 0; i < Math.min(3, podiumOrder.size()); i++) {
            UUID uuid = podiumOrder.get(i);
            lastPodiumPlayers.add(uuid);
            ServerPlayer ranked = level.getServer().getPlayerList().getPlayer(uuid);
            String name = ranked != null ? ranked.getName().getString() : PlayerStatsManager.getRecord(uuid).name();
            lastPodium.add(name + "  •  " + points.getOrDefault(uuid, 0) + " runder");
        }
        // A win streak counts consecutive match victories, never rounds survived.
        // Every participant other than the declared winner has lost this match.
        for (UUID participantId : players) {
            ServerPlayer participant = level.getServer().getPlayerList().getPlayer(participantId);
            if (participant != null) {
                PlayerStatsManager.recordMatchPlayed(level.getServer(), participant, lastPodiumPlayers.contains(participantId));
                AchievementManager.record(participant, "matches", 1);
                if (winner == null || !participantId.equals(winner.getUUID())) {
                    AchievementManager.record(participant, "losses", 1);
                }
            }
            if (winner == null || !participantId.equals(winner.getUUID())) {
                PlayerStatsManager.breakStreak(level.getServer(), participantId);
            }
        }
        if (winner != null) {
            PlayerStatsManager.recordWin(level.getServer(), winner);
            AchievementManager.record(winner, "wins", 1);
            DailyChallengeManager.recordWin(level.getServer(), winner);
            level.sendParticles(ParticleTypes.FIREWORK, winner.getX(), winner.getY() + 1.5, winner.getZ(),
                    90, 2.4, 2.0, 2.4, 0.18);
            level.sendParticles(ParticleTypes.END_ROD, winner.getX(), winner.getY() + 1.0, winner.getZ(),
                    36, 1.4, 1.2, 1.4, 0.04);
            level.sendParticles(ParticleTypes.FIREWORK, winner.getX(), winner.getY() + 2.0, winner.getZ(),
                    120, 3.5, 2.5, 3.5, 0.28);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, winner.getX(), winner.getY() + 1.0, winner.getZ(),
                    100, 2.8, 1.8, 2.8, 0.18);
            ServerPlayer mvp = players.stream()
                    .map(uuid -> level.getServer().getPlayerList().getPlayer(uuid))
                    .filter(java.util.Objects::nonNull)
                    .max(java.util.Comparator
                            .comparingInt((ServerPlayer candidate) -> points.getOrDefault(candidate.getUUID(), 0))
                            .thenComparingInt(candidate -> powerupsCollected.getOrDefault(candidate.getUUID(), 0)))
                    .orElse(winner);
            PlayerStatsManager.recordMvp(level.getServer(), mvp);
            Component title = Component.literal(winner.getName().getString())
                    .withStyle(ChatFormatting.GREEN);
            Component subtitle = Component.literal("er vinneren av denne matchen!")
                    .withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC);
            for (UUID uuid : players) {
                ServerPlayer viewer = level.getServer().getPlayerList().getPlayer(uuid);
                if (viewer == null) continue;
                viewer.connection.send(new ClientboundSetTitlesAnimationPacket(10, 100, 20));
                viewer.connection.send(new ClientboundSetTitleTextPacket(title));
                viewer.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            }
            broadcast(Component.literal("🏆 " + winner.getName().getString() + " VANT BLOCK PARTY! 🏆")
                    .withStyle(ChatFormatting.GREEN));
            broadcast(Component.literal("MVP: " + mvp.getName().getString() + "  •  "
                    + points.getOrDefault(mvp.getUUID(), 0) + " runder overlevd  •  "
                    + powerupsCollected.getOrDefault(mvp.getUUID(), 0) + " Power-Ups")
                    .withStyle(ChatFormatting.YELLOW));
        } else if (alive.isEmpty()) {
            broadcast(Component.literal("BlockParty er ferdig – ingen overlevde denne gangen.").withStyle(ChatFormatting.RED));
        } else {
            broadcast(Component.literal("🏆 " + getMatchRoundLimit() + " RUNDER FULLFØRT! Alle gjenværende spillere vinner! 🏆")
                    .withStyle(ChatFormatting.GREEN));
        }

        for (UUID uuid : players) {
            ServerPlayer participant = level.getServer().getPlayerList().getPlayer(uuid);
            if (participant == null) continue;
            boolean isWinner = winner != null && uuid.equals(winner.getUUID());
            int placement = lastPodiumPlayers.indexOf(uuid) + 1;
            String placeText = placement > 0 ? placement + ". plass" : "Fullført";
            // Match-finished card: compact green heading and a centered result block.
            final int headingStrokesPerSide = 13;
            final int headingWidth = headingStrokesPerSide * 8 + 8 + minecraftTextWidth("MATCH FERDIG");
            final int bottomStrokes = 48;
            Component resultHeading = Component.literal(" ".repeat(headingStrokesPerSide))
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH)
                    .append(Component.literal(" ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal("MATCH FERDIG")
                            .withStyle(style -> style.withColor(ChatFormatting.WHITE)
                                    .withBold(true).withStrikethrough(false)))
                    .append(Component.literal(" ").withStyle(ChatFormatting.GREEN))
                    .append(Component.literal(" ".repeat(headingStrokesPerSide))
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH));

            String roundsText = "Runder overlevd: " + points.getOrDefault(uuid, 0);
            String powerUpsText = "Power-Ups samlet: " + powerupsCollected.getOrDefault(uuid, 0);
            String placementText = "Plassering: " + placeText;
            String timeText = "Tid: " + formatSeconds((int) lastMatchDurationTicks) + " sekunder";
            String winnerText = "Vinner: " + (winner != null ? winner.getGameProfile().getName() : "Ingen");

            participant.sendSystemMessage(Component.empty());
            participant.sendSystemMessage(resultHeading);
            participant.sendSystemMessage(Component.empty());
            participant.sendSystemMessage(centerWithinDivider(
                    Component.literal("Runder overlevd: ").withStyle(ChatFormatting.GRAY)
                            .append(Component.literal(Integer.toString(points.getOrDefault(uuid, 0))).withStyle(ChatFormatting.WHITE)),
                    roundsText, headingWidth));
            participant.sendSystemMessage(centerWithinDivider(
                    Component.literal("Power-Ups samlet: ").withStyle(ChatFormatting.GRAY)
                            .append(Component.literal(Integer.toString(powerupsCollected.getOrDefault(uuid, 0))).withStyle(ChatFormatting.GREEN)),
                    powerUpsText, headingWidth));
            participant.sendSystemMessage(centerWithinDivider(
                    Component.literal("Plassering: ").withStyle(ChatFormatting.GRAY)
                            .append(Component.literal(placeText).withStyle(placement == 1 ? ChatFormatting.GOLD : ChatFormatting.YELLOW)),
                    placementText, headingWidth));
            participant.sendSystemMessage(centerWithinDivider(
                    Component.literal(timeText).withStyle(ChatFormatting.GRAY), timeText, headingWidth));
            participant.sendSystemMessage(Component.empty());
            participant.sendSystemMessage(centerWithinDivider(
                    Component.literal(winnerText).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                    winnerText, headingWidth));
            participant.sendSystemMessage(Component.empty());
            participant.sendSystemMessage(Component.literal(" ".repeat(bottomStrokes))
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.STRIKETHROUGH));
            participant.sendSystemMessage(Component.empty());
        }
        Podium2Manager.publishResults(level.getServer(), lastPodiumPlayers);
        phase = Phase.FINISHING;
        timerTicks = 120;
    }

    public void stop(MinecraftServer server) {
        if (phase == Phase.WAITING && players.isEmpty()) return;
        broadcast(Component.literal("BlockParty ble stoppet av en administrator.").withStyle(ChatFormatting.RED));
        endGame(server);
    }

    private void endGame(MinecraftServer server) {
        stopMusic();
        hideScoreboard(server);
        for (UUID uuid : players) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) player.displayClientMessage(Component.empty(), true);
        }
        clearActivePowerUps(server);
        clearLeapFeathers(server);
        removeActiveBeacon();
        restoreOriginalFloor();
        restoreOriginalArenaAccents();

        // The match is fully over: return every participant, including the winner and
        // eliminated spectators, to the BlockParty lobby. They remain in the session
        // until they explicitly use /bp leave or the redstone-dust leave item.
        for (UUID uuid : new HashSet<>(players)) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) continue;

            clearPlayerRoundPowerUps(player);
            player.removeEffect(MobEffects.NIGHT_VISION);
            player.setGameMode(GameType.ADVENTURE);
            player.getInventory().clearContent();
            // Returning to the lobby resets enrollment: only the Nether Star remains,
            // positioned in hotbar slot 5 until the player opts into the next match.
            player.getInventory().setItem(4, createJoinGameItem());
            player.getInventory().selected = 4;
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
            teleportToLobby(player);
            showLobbyStatsSidebar(player);
            if ("xmas".equals(id)) {
                sendMusicControl(player, XMAS_AMBIENT_SOUND, MusicControlPayload.LOOP);
            }
            player.inventoryMenu.broadcastChanges();
            sendSystemMessage(player, Component.literal("Takk for at du spilte BlockParty!")
                    .withStyle(ChatFormatting.GREEN));
            sendSystemMessage(player, Component.literal("Trykk på stjernen for å bli med på neste runde!")
                    .withStyle(ChatFormatting.GREEN));
        }

        // The legacy physical winner podium is retired. Everyone stays in the lobby;
        // results are shown by the configured Podium2Manager displays instead.
        podiumDisplayTicks = 0;
        podiumFireworksTicks = 0;
        podiumFreezeTicks.clear();
        podiumFreezePositions.clear();

        alive.clear();
        eliminatedPlayers.clear();
        pendingEliminations.clear();
        players.clear();
        musicVotingUnlocked.clear();
        musicVotes.clear();
        // Song-vote attempt limits belong to one match only. Reset for everyone
        // when the match ends so returning lobby players can vote next match.
        musicVoteChanges.clear();
        selectedMusicTrackId = null;
        selectedMusicWasRandom = false;
        cottonPickerPlayers.clear();
        points.clear();
        powerupsCollected.clear();
        leapFallProtection.clear();
        luckyLanding.clear();
        matchStartPersonalBest.clear();
        personalBestNotified.clear();
        scannerTicks.clear();
        extendedPowerupExpiryRounds.clear();
        fakeDisplayedColors.clear();
        pumpkinVisionPlayers.clear();
        pumpkinVisionExpiryTicks.clear();
        panicModePlayers.clear();
        activeRoundEvent = RoundEvent.NONE;
        secondaryTargetColor = null;
        lastRoundEvent = RoundEvent.NONE;
        nextEventRound = 3;
        roundEventElapsedTicks = 0;
        rainbowSwitchesRemaining = 0;
        invisibleColorsHidden = false;
        blizzardRoundsRemaining = 0;
        infectedFloorBlocks.clear();
        pendingTntRainBombs.clear();
        slipperyMomentum.clear();
        colorHuntColors.clear();
        gameMode = GameMode.CLASSIC;
        matchStartTick = 0L;
        phase = Phase.WAITING;
        timerTicks = 0;
        matchWinnerId = null;
        round = 0;
        targetColor = null;
        updateArenaWelcomeDisplay();
        previousTargetColor = null;
        previousPattern = -1;
        lastPowerupRound = -10;
        soloMode = false;
        lastEliminatedPlayer = null;
        debugMode = false;
        debugBotId = null;
        if (level != null && originalDayTime != Long.MIN_VALUE) {
            level.setDayTime(originalDayTime);
            if (originalDaylightCycle != null) {
                level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(originalDaylightCycle, server);
            }
            if (originalWeatherCycle != null) {
                level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(originalWeatherCycle, server);
            }
            originalDayTime = Long.MIN_VALUE;
            teleportSunsetStartTime = Long.MIN_VALUE;
            teleportSunsetEndTime = Long.MIN_VALUE;
            originalDaylightCycle = null;
            originalWeatherCycle = null;
        }
        refreshLobbyDisplays();
        updateScoreboard(server);
    }

    private void restorePlayerState(ServerPlayer player) {
        UUID uuid = player.getUUID();
        leapFallProtection.remove(uuid);
        Set<Holder<MobEffect>> effects = roundPowerupEffects.remove(uuid);
        if (effects != null) for (Holder<MobEffect> effect : effects) player.removeEffect(effect);

        // End any in-progress item use from the lobby controls before restoring the
        // player's Survival state. This avoids a stale use/action state on the client.
        player.stopUsingItem();

        // Leaving BlockParty always returns the player to normal Survival.
        originalGameModes.remove(uuid);
        player.setGameMode(GameType.SURVIVAL);

        FoodSnapshot food = originalFoodStates.remove(uuid);
        if (food != null) food.restore(player);

        InventorySnapshot held = originalHeldItems.remove(uuid);
        if (held != null) held.restore(player);

        // Explicitly synchronize abilities, selected hotbar slot and inventory.
        // The Survival game-mode packet normally handles this, but the explicit refresh
        // prevents Adventure-mode interaction state from lingering after /bp leave.
        player.onUpdateAbilities();
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(
                player.getInventory().selected));
    }


    private void teleportToSpectatorWalkway(ServerPlayer player) {
        if (level == null || pos1 == null || pos2 == null) return;
        if (spectatorSpawn != null) {
            BlockPos feet = spectatorSpawn;
            if (level.hasChunkAt(feet) && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                    && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
                player.teleportTo(level, feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D,
                        spectatorSpawnYaw, 0.0F);
                player.setDeltaMovement(0.0, 0.0, 0.0);
                player.fallDistance = 0.0F;
                return;
            }
            BlockPartyMod.LOGGER.warn("Custom spectator spawn for arena '{}' is not safe at {}; using automatic fallback.",
                    id, feet.toShortString());
        }
        int minX = Math.min(pos1.getX(), pos2.getX());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());

        if ("xmas".equals(id)) {
            // Xmas spectator houses are built around the outside of the dance floor.
            // Search the full side/front perimeter and require a real roof above a
            // supported, two-block-high interior. The lobby volume is explicitly excluded.
            BlockPos best = null;
            int bestScore = Integer.MIN_VALUE;
            int floorY = pos1.getY();
            for (int y = floorY + 1; y <= floorY + 24; y++) {
                for (int x = minX - 20; x <= maxX + 20; x++) {
                    for (int z = minZ - 20; z <= maxZ + 20; z++) {
                        // Never select the indoor lobby as a spectator destination.
                        if (Math.abs(x - lobbyX) <= 22
                                && z >= lobbyZ - 18 && z <= lobbyZ + 38) continue;
                        boolean outsideFloor = x < minX - 1 || x > maxX + 1
                                || z < minZ - 1 || z > maxZ + 1;
                        if (!outsideFloor) continue;
                        BlockPos feet = new BlockPos(x, y, z);
                        BlockPos below = feet.below();
                        if (!level.hasChunkAt(feet)
                                || !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                                || !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                                || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;

                        int roofDistance = 0;
                        for (int dy = 2; dy <= 6; dy++) {
                            BlockPos roof = feet.above(dy);
                            if (level.getBlockState(roof).isFaceSturdy(level, roof, Direction.DOWN)) {
                                roofDistance = dy;
                                break;
                            }
                        }
                        if (roofDistance == 0) continue;

                        int walls = 0;
                        for (Direction dir : Direction.Plane.HORIZONTAL) {
                            BlockPos side = feet.relative(dir);
                            if (!level.getBlockState(side).getCollisionShape(level, side).isEmpty()
                                    || !level.getBlockState(side.above()).getCollisionShape(level, side.above()).isEmpty()) walls++;
                        }
                        if (walls < 1) continue;

                        // Prefer enclosed spectator houses close to the floor perimeter,
                        // with a normal-height ceiling and away from the lobby.
                        int edgeDistance = Math.min(Math.min(Math.abs(x - minX), Math.abs(x - maxX)),
                                Math.min(Math.abs(z - minZ), Math.abs(z - maxZ)));
                        int score = walls * 100 - Math.abs(roofDistance - 3) * 12
                                - Math.abs(edgeDistance - 5) * 5
                                - Math.abs(y - (floorY + 5)) * 2;
                        if (score > bestScore) {
                            bestScore = score;
                            best = feet;
                        }
                    }
                }
            }

            if (best == null) {
                // Do not silently dump eliminated players into the lobby. Pick a safe
                // supported point on the outside perimeter as a last resort.
                double bestDistance = Double.MAX_VALUE;
                for (int y = floorY + 1; y <= floorY + 12; y++) {
                    for (int x = minX - 18; x <= maxX + 18; x++) {
                        for (int z = minZ - 18; z <= maxZ + 18; z++) {
                            if (Math.abs(x - lobbyX) <= 22 && z >= lobbyZ - 18 && z <= lobbyZ + 38) continue;
                            if (!(x < minX - 1 || x > maxX + 1 || z < minZ - 1 || z > maxZ + 1)) continue;
                            BlockPos feet = new BlockPos(x, y, z), below = feet.below();
                            if (!level.hasChunkAt(feet)
                                    || !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                                    || !level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                                    || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) continue;
                            double distance = Math.abs(x - (minX + maxX) / 2.0)
                                    + Math.abs(z - (minZ + maxZ) / 2.0) + Math.abs(y - (floorY + 4)) * 2.0;
                            if (distance < bestDistance) { bestDistance = distance; best = feet; }
                        }
                    }
                }
                if (best == null) {
                    BlockPartyMod.LOGGER.error("Fant ingen trygg spectatorplass utenfor Xmas-dansegulvet.");
                    return;
                }
                BlockPartyMod.LOGGER.warn("Fant ikke et hus-interiør i Xmas-arenaen; bruker trygg plass på utsiden av gulvet.");
            }

            float facing = (float) (Math.toDegrees(Math.atan2(
                    (minZ + maxZ) / 2.0 - (best.getZ() + 0.5),
                    (minX + maxX) / 2.0 - (best.getX() + 0.5))) - 90.0);
            player.teleportTo(level, best.getX() + 0.5, best.getY(), best.getZ() + 0.5, facing, 0.0F);
            player.setDeltaMovement(0.0, 0.0, 0.0);
            player.fallDistance = 0.0F;
            return;
        }

        int centerX = minX + (maxX - minX + 1) / 2;
        int centerZ = minZ + (maxZ - minZ + 1) / 2;
        int x;
        int z;
        // Classic arena uses its purpose-built raised spectator ring.
        if (Math.abs(player.getX() - centerX) > Math.abs(player.getZ() - centerZ)) {
            x = player.getX() < centerX ? minX - 6 : maxX + 6;
            z = Math.max(minZ - 2, Math.min(maxZ + 2, player.blockPosition().getZ()));
        } else {
            z = player.getZ() < centerZ ? minZ - 6 : maxZ + 6;
            x = Math.max(minX - 2, Math.min(maxX + 2, player.blockPosition().getX()));
        }
        int y = pos1.getY() + ArenaGenerator.SPECTATOR_HEIGHT + 1;
        player.teleportTo(level, x + 0.5, y, z + 0.5, player.getYRot(), 0.0F);
        player.setDeltaMovement(0.0, 0.0, 0.0);
        player.fallDistance = 0.0F;
    }

    private void restoreOriginalFloor() {
        if (level == null) return;
        for (Map.Entry<BlockPos, BlockState> entry : originalFloorSnapshot.entrySet()) {
            level.setBlock(entry.getKey(), entry.getValue(), 3);
        }
        floorSnapshot.clear();
        floorSnapshot.putAll(originalFloorSnapshot);
    }

    private void hideLobbyLeaderboard() {
        if (level == null || !lobbySet) return;
        // Search the complete arena + lobby footprint, not just the current lobby panel.
        // Older builds briefly spawned the leaderboard on the arena wall, so this also
        // removes those stale displays when a match starts.
        double minX = lobbyX - 70.0;
        double maxX = lobbyX + 70.0;
        double minZ = lobbyZ - 110.0;
        double maxZ = lobbyZ + ("xmas".equals(id) ? 145.0 : 75.0);
        double minY = lobbyY - 30.0;
        double maxY = lobbyY + 55.0;
        if (leaderboardCenter != null) {
            minX = Math.min(minX, leaderboardCenter.getX() - 28.0);
            maxX = Math.max(maxX, leaderboardCenter.getX() + 28.0);
            minZ = Math.min(minZ, leaderboardCenter.getZ() - 28.0);
            maxZ = Math.max(maxZ, leaderboardCenter.getZ() + 28.0);
            minY = Math.min(minY, leaderboardCenter.getY() - 12.0);
            maxY = Math.max(maxY, leaderboardCenter.getY() + 12.0);
        }
        if (pos1 != null && pos2 != null) {
            minX = Math.min(minX, Math.min(pos1.getX(), pos2.getX()) - 24.0);
            maxX = Math.max(maxX, Math.max(pos1.getX(), pos2.getX()) + 24.0);
            minZ = Math.min(minZ, Math.min(pos1.getZ(), pos2.getZ()) - 30.0);
            maxZ = Math.max(maxZ, Math.max(pos1.getZ(), pos2.getZ()) + 30.0);
            minY = Math.min(minY, Math.min(pos1.getY(), pos2.getY()) - 20.0);
            maxY = Math.max(maxY, Math.max(pos1.getY(), pos2.getY()) + 35.0);
        }
        AABB area = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                display -> isLeaderboardHologram(display.getTags()))) old.discard();
        for (ArmorStand old : level.getEntitiesOfClass(ArmorStand.class, area,
                stand -> isLeaderboardHologram(stand.getTags()))) old.discard();
    }

    private boolean isLeaderboardHologram(Set<String> tags) {
        for (String raw : tags) {
            String tag = raw.toLowerCase(java.util.Locale.ROOT);
            if (tag.contains("leaderboard") || tag.contains("lb_") || tag.contains("top10")) return true;
        }
        return false;
    }

    /** Refreshes the lobby-only leaderboard. Its text is hidden while players are in the arena. */
    private void refreshLobbyLeaderboard() {
        if (level == null || !lobbySet) return;
        if (manuallyConfigured && leaderboardCenter == null) return;
        // Xmas uses its left black wall exclusively for the music-voting display.
        // Remove legacy leaderboard/command holograms there and never recreate them.
        if ("xmas".equals(id)) {
            hideLobbyLeaderboard();
            return;
        }
        if (phase == Phase.COUNTDOWN || phase == Phase.TELEPORT_COUNTDOWN || phase == Phase.PREPARE || phase == Phase.FALL
                || phase == Phase.WAITING_FOR_COLOR || phase == Phase.FINISHING) {
            hideLobbyLeaderboard();
            return;
        }
        hideLobbyLeaderboard();
        boolean xmasLobby = "xmas".equals(id);
        boolean customBoard = leaderboardCenter != null;
        // The builder can place the leaderboard on any wall and rotate the complete
        // two-panel layout without mirroring or locking its text to one compass side.
        double boardX = customBoard ? leaderboardCenter.getX() + 0.5 : (xmasLobby ? lobbyX - 22.0 : lobbyX + 30.0);
        double boardY = customBoard ? leaderboardCenter.getY() + 0.5 : lobbyY + 8.0;
        double boardZ = customBoard ? leaderboardCenter.getZ() + 0.5 : (xmasLobby ? lobbyZ - 1.0 : lobbyZ + 18.5);
        float boardYaw = customBoard ? leaderboardYaw : (xmasLobby ? -90.0F : 90.0F);
        double rightX = -Math.cos(Math.toRadians(boardYaw));
        double rightZ = -Math.sin(Math.toRadians(boardYaw));
        double commandsX = customBoard ? boardX + rightX * 17.0 : (xmasLobby ? lobbyX + 22.0 : boardX);
        double commandsZ = customBoard ? boardZ + rightZ * 17.0 : (xmasLobby ? lobbyZ - 1.0 : lobbyZ - 6.5);
        BlockPos anchor = BlockPos.containing(boardX, boardY, boardZ);
        if (!level.hasChunkAt(anchor)) return;

        String tag = "blockparty_lb_" + id;
        // Both panels share one cleanup region and tag, so periodic refreshes cannot duplicate text.
        AABB area = customBoard
                ? new AABB(Math.min(boardX, commandsX) - 8.0, boardY - 12.0, Math.min(boardZ, commandsZ) - 8.0,
                        Math.max(boardX, commandsX) + 8.0, boardY + 12.0, Math.max(boardZ, commandsZ) + 8.0)
                : new AABB(Math.min(boardX, commandsX) - 5.0, lobbyY - 1.0, lobbyZ - 24.0,
                        Math.max(boardX, commandsX) + 5.0, lobbyY + 16.0, lobbyZ + ("xmas".equals(id) ? 100.0 : 32.0));
        for (Display.TextDisplay old : level.getEntitiesOfClass(Display.TextDisplay.class, area,
                display -> display.getTags().contains(tag))) old.discard();
        for (ArmorStand old : level.getEntitiesOfClass(ArmorStand.class, area,
                stand -> stand.getTags().contains(tag))) old.discard();

        // LEADERBOARD PANEL — keep a constant vertical centre regardless of list length.
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("TOPPLISTE").withStyle(ChatFormatting.YELLOW));
        lines.add(Component.literal("TOPP 5 DANSERE  •  POENG  •  SEIRE").withStyle(ChatFormatting.GREEN));
        List<PlayerStatsManager.PlayerRecord> top = PlayerStatsManager.topPlayers(5);
        if (top.isEmpty()) {
            lines.add(Component.literal("Ingen poeng ennå – overlev en runde for å få poeng!").withStyle(ChatFormatting.GRAY));
        } else {
            for (int i = 0; i < top.size(); i++) {
                PlayerStatsManager.PlayerRecord record = top.get(i);
                PlayerStatsManager.Rank rank = PlayerStatsManager.getRank(record.points());
                ChatFormatting placeColor = i == 0 ? ChatFormatting.GREEN : i == 1 ? ChatFormatting.YELLOW : ChatFormatting.GRAY;
                lines.add(Component.literal("#" + (i + 1) + "  ").withStyle(placeColor)
                        .append(Component.literal(record.name()).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal("   " + record.points() + " poeng").withStyle(ChatFormatting.GREEN))
                        .append(Component.literal("   " + record.wins() + (record.wins() == 1 ? " seier" : " seire")).withStyle(ChatFormatting.GOLD))
                        .append(Component.literal("   " + rank.name()).withStyle(ChatFormatting.AQUA)));
            }
        }
        lines.add(Component.literal("/bp leaderboard  •  /bp ranklist").withStyle(ChatFormatting.YELLOW));

        double panelCenterY = customBoard ? boardY : lobbyY + 7.0; // custom anchor is the panel centre
        double lineSpacing = 0.95;
        double firstLineY = panelCenterY + (lines.size() - 1) * lineSpacing / 2.0;
        for (int i = 0; i < lines.size(); i++) {
            float scale = i == 0 ? 1.9F : (i == 1 ? 1.25F : (i == lines.size() - 1 ? 0.95F : 1.0F));
            double y = firstLineY - i * lineSpacing;
            BlockPartyText.spawnTextDisplay(level, boardX, y, boardZ, boardYaw, lines.get(i), scale, tag);
        }

        // COMMANDS PANEL — the three most useful player commands and what they do.
        List<Component> commandLines = List.of(
                Component.literal("NYTTIGE KOMMANDOER").withStyle(ChatFormatting.YELLOW),
                Component.literal("/bp leaderboard").withStyle(ChatFormatting.YELLOW),
                Component.literal("Se topp 5 spillere").withStyle(ChatFormatting.GRAY),
                Component.literal("/bp ranklist").withStyle(ChatFormatting.YELLOW),
                Component.literal("Se alle ranker og poengkrav").withStyle(ChatFormatting.GRAY),
                Component.literal("/bp profile").withStyle(ChatFormatting.YELLOW),
                Component.literal("Se din rank, poeng og statistikk").withStyle(ChatFormatting.GRAY)
        );
        double commandSpacing = 1.05;
        double commandFirstY = panelCenterY + (commandLines.size() - 1) * commandSpacing / 2.0;
        for (int i = 0; i < commandLines.size(); i++) {
            float scale = i == 0 ? 1.65F : (i % 2 == 1 ? 1.15F : 0.78F);
            double y = commandFirstY - i * commandSpacing;
            BlockPartyText.spawnTextDisplay(level, commandsX, y, commandsZ, customBoard ? boardYaw : 90.0F,
                    commandLines.get(i), scale, tag);
        }
    }

    private void teleportToLobby(ServerPlayer player) {
        if (level != null && lobbySet) player.teleportTo(level, lobbyX, lobbyY, lobbyZ, lobbyYaw, lobbyPitch);
    }

    private void teleportToRandomFloorTile(ServerPlayer player) {
        if (level == null || pos1 == null || pos2 == null) {
            sendSystemMessage(player, Component.literal("Kunne ikke starte matchen: arenaen mangler gyldige gulvposisjoner.")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        int minX = Math.min(pos1.getX(), pos2.getX());
        int maxX = Math.max(pos1.getX(), pos2.getX());
        int minZ = Math.min(pos1.getZ(), pos2.getZ());
        int maxZ = Math.max(pos1.getZ(), pos2.getZ());
        int floorY = pos1.getY();

        // Light blocks and other non-colliding utility blocks above the dancefloor
        // must not make a valid spawn tile appear occupied.
        List<BlockPos> safeTiles = floorSnapshot.keySet().stream()
                .filter(pos -> pos.getY() == floorY
                        && pos.getX() >= minX && pos.getX() <= maxX
                        && pos.getZ() >= minZ && pos.getZ() <= maxZ
                        && level.getBlockState(pos).isSolid()
                        && BlockPartyColors.isConcrete(level.getBlockState(pos))
                        && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                        && level.getBlockState(pos.above(2)).getCollisionShape(level, pos.above(2)).isEmpty())
                .toList();

        // Last-resort fallback: choose any concrete tile with clear player space.
        // Never throw from match startup; a bad arena configuration must not crash the server.
        if (safeTiles.isEmpty()) {
            safeTiles = floorSnapshot.keySet().stream()
                    .filter(pos -> pos.getY() == floorY
                            && pos.getX() >= minX && pos.getX() <= maxX
                            && pos.getZ() >= minZ && pos.getZ() <= maxZ
                            && BlockPartyColors.isConcrete(level.getBlockState(pos))
                            && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                            && level.getBlockState(pos.above(2)).getCollisionShape(level, pos.above(2)).isEmpty())
                    .toList();
        }
        if (safeTiles.isEmpty()) {
            sendSystemMessage(player, Component.literal("Fant ingen trygg spawnplass på dansegulvet. Matchen ble avbrutt uten å krasje serveren.")
                    .withStyle(ChatFormatting.RED));
            return;
        }

        BlockPos tile = safeTiles.get(random.nextInt(safeTiles.size()));
        double x = tile.getX() + 0.5;
        double y = tile.getY() + 1.01;
        double z = tile.getZ() + 0.5;
        player.stopRiding();
        player.setDeltaMovement(0.0, 0.0, 0.0);
        player.fallDistance = 0.0F;
        player.teleportTo(level, x, y, z, player.getYRot(), 0.0F);
        player.setDeltaMovement(0.0, 0.0, 0.0);
        player.fallDistance = 0.0F;
        player.setOnGround(true);
    }

    private boolean isGameInProgress() {
        return phase == Phase.COUNTDOWN || phase == Phase.TELEPORT_COUNTDOWN || phase == Phase.PREPARE || phase == Phase.FALL
                || phase == Phase.WAITING_FOR_COLOR || phase == Phase.MEMORY_REVEAL
                || phase == Phase.MEMORY_FIND || phase == Phase.FINISHING;
    }

    private static String formatSeconds(int ticks) {
        if (ticks % 20 == 0) return Integer.toString(ticks / 20);
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0);
    }

    private static MutableComponent blockPartyBrand() {
        return Component.literal("B").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("l").withStyle(ChatFormatting.GREEN))
                .append(Component.literal("o").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("c").withStyle(ChatFormatting.GOLD))
                .append(Component.literal("k").withStyle(ChatFormatting.RED))
                .append(Component.literal("Party").withStyle(ChatFormatting.DARK_AQUA));
    }

    private static MutableComponent blockPartyPrefix() {
        return Component.literal("B").withStyle(ChatFormatting.AQUA)
                .append(Component.literal("l").withStyle(ChatFormatting.GREEN))
                .append(Component.literal("o").withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("c").withStyle(ChatFormatting.GOLD))
                .append(Component.literal("k").withStyle(ChatFormatting.RED))
                .append(Component.literal("Party").withStyle(ChatFormatting.DARK_AQUA))
                .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component withBlockPartyPrefix(Component message) {
        return blockPartyPrefix().append(message);
    }

    private static void sendSystemMessage(ServerPlayer player, Component message) {
        if (player != null) player.sendSystemMessage(withBlockPartyPrefix(message));
    }

    private static void sendCenteredSystemMessage(ServerPlayer player, Component message, String plainText) {
        if (player != null) {
            player.sendSystemMessage(centerMatchResultLine(message, plainText));
        }
    }

    public void broadcast(Component message) {
        if (level == null) return;
        for (UUID uuid : players) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            if (player != null) player.sendSystemMessage(withBlockPartyPrefix(message));
        }
    }

    private void broadcastActionBar(Component message) {
        if (level == null) return;
        for (UUID uuid : players) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
            // Action-bar/HUD notices must not carry the chat-only BlockParty prefix.
            if (player != null) player.displayClientMessage(message, true);
        }
    }

    public String getStatusText() {
        return "Arena " + id + " | Status: " + phase.name() + " | Spillere: " + players.size() + " | Runde: " + round + "/" + getMatchRoundLimit() + " | Power-ups: " + activeBeacons.size();
    }

    public void setLoadedCorners(BlockPos first, BlockPos second) {
        this.pos1 = first;
        this.pos2 = second;
    }

    public void setLoadedRegionCorners(BlockPos first, BlockPos second) {
        this.regionPos1 = first;
        this.regionPos2 = second;
    }

    public void setLoadedColorRingCorners(BlockPos first, BlockPos second) {
        this.colorRingPos1 = first;
        this.colorRingPos2 = second;
    }

    public void setLoadedDisplayCenter(BlockPos displayCenter) {
        setDisplayCenter(displayCenter);
    }

    public String getDimensionId() {
        return level.dimension().location().toString();
    }

    private record FoodSnapshot(int foodLevel, float saturation, float exhaustion) {
        private static FoodSnapshot capture(ServerPlayer player) {
            var food = player.getFoodData();
            return new FoodSnapshot(food.getFoodLevel(), food.getSaturationLevel(), food.getExhaustionLevel());
        }

        private void restore(ServerPlayer player) {
            var food = player.getFoodData();
            food.setFoodLevel(foodLevel);
            food.setSaturation(saturation);
            food.setExhaustion(exhaustion);
        }
    }

    private record InventorySnapshot(List<ItemStack> main, List<ItemStack> armor,
                                     List<ItemStack> offhand, int selectedSlot) {
        private static InventorySnapshot capture(ServerPlayer player) {
            var inventory = player.getInventory();
            return new InventorySnapshot(
                    inventory.items.stream().map(ItemStack::copy).toList(),
                    inventory.armor.stream().map(ItemStack::copy).toList(),
                    inventory.offhand.stream().map(ItemStack::copy).toList(),
                    inventory.selected);
        }

        private void restore(ServerPlayer player) {
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.items.size(); i++)
                inventory.items.set(i, i < main.size() ? main.get(i).copy() : ItemStack.EMPTY);
            for (int i = 0; i < inventory.armor.size(); i++)
                inventory.armor.set(i, i < armor.size() ? armor.get(i).copy() : ItemStack.EMPTY);
            for (int i = 0; i < inventory.offhand.size(); i++)
                inventory.offhand.set(i, i < offhand.size() ? offhand.get(i).copy() : ItemStack.EMPTY);
            inventory.selected = Math.max(0, Math.min(8, selectedSlot));
            // Mark the complete inventory dirty after restoring all three independent
            // containers; the menu broadcast then synchronizes armor and offhand too.
            inventory.setChanged();
            player.inventoryMenu.broadcastChanges();
        }
    }
}
