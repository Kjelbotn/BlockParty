package no.bangerfabrikken.blockparty;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import no.bangerfabrikken.blockparty.network.MusicControlPayload;
import no.bangerfabrikken.blockparty.network.PowerUpVisualPayload;
import no.bangerfabrikken.blockparty.network.BlockPartyHudPayload;
import no.bangerfabrikken.blockparty.network.MatchTransitionPayload;
import no.bangerfabrikken.blockparty.network.MatchToastPayload;
import no.bangerfabrikken.blockparty.network.RoundEventIntroPayload;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import no.bangerfabrikken.blockparty.arena.ArenaManager;
import no.bangerfabrikken.blockparty.arena.BlockPartyMenuTypes;
import no.bangerfabrikken.blockparty.arena.AchievementManager;
import no.bangerfabrikken.blockparty.arena.DailyChallengeManager;
import no.bangerfabrikken.blockparty.arena.PlayerStatsManager;
import no.bangerfabrikken.blockparty.arena.MusicTrackManager;
import no.bangerfabrikken.blockparty.podium.Podium2Manager;
import no.bangerfabrikken.blockparty.podium.PodiumNpcEntities;
import no.bangerfabrikken.blockparty.command.BlockPartyCommands;
import no.bangerfabrikken.blockparty.sound.ModSounds;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;
import org.slf4j.Logger;

@Mod(BlockPartyMod.MOD_ID)
public final class BlockPartyMod {
    private static MutableComponent blockPartySystemPrefix() {
        return Component.literal("B").withStyle(net.minecraft.ChatFormatting.AQUA)
                .append(Component.literal("l").withStyle(net.minecraft.ChatFormatting.GREEN))
                .append(Component.literal("o").withStyle(net.minecraft.ChatFormatting.YELLOW))
                .append(Component.literal("c").withStyle(net.minecraft.ChatFormatting.GOLD))
                .append(Component.literal("k").withStyle(net.minecraft.ChatFormatting.RED))
                .append(Component.literal("Party").withStyle(net.minecraft.ChatFormatting.DARK_AQUA))
                .append(Component.literal(" | ").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
    }

    private static void sendSystemMessage(ServerPlayer player, Component message) {
        player.sendSystemMessage(blockPartySystemPrefix().append(message));
    }
    public static final String MOD_ID = "blockparty";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final String PRESENCE_ENDPOINT = "https://blockparty-live-api.rockthatclock.workers.dev/internal/presence-event";
    private static final HttpClient PRESENCE_HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static int presenceHeartbeatTicks;
    private static boolean presenceConfigWarningLogged;

    public BlockPartyMod(IEventBus modEventBus) {
        modEventBus.addListener(this::registerPayloads);
        modEventBus.addListener(this::onEntityAttributeCreation);
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(this::onCommand);
        NeoForge.EVENT_BUS.addListener(this::onServerChat);
        NeoForge.EVENT_BUS.addListener(this::onServerTickPre);
        NeoForge.EVENT_BUS.addListener(this::onServerTick);
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        NeoForge.EVENT_BUS.addListener(this::onServerStopping);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener(this::onPlayerLogout);
        NeoForge.EVENT_BUS.addListener(this::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(this::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(this::onItemToss);
        NeoForge.EVENT_BUS.addListener(this::onBlockBreak);
        NeoForge.EVENT_BUS.addListener(this::onBlockPlace);
        NeoForge.EVENT_BUS.addListener(this::onEntityJoinLevel);
        NeoForge.EVENT_BUS.addListener(this::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(this::onLivingAttack);
        NeoForge.EVENT_BUS.addListener(this::onLivingFall);
        ModSounds.register(modEventBus);
        BlockPartyMenuTypes.register(modEventBus);
        PodiumNpcEntities.register(modEventBus);

        LOGGER.info("BlockParty {} initialised", "0.19.14-alpha");
    }

    /** Register the vanilla mob attributes required before a podium NPC can be constructed. */
    private void onEntityAttributeCreation(EntityAttributeCreationEvent event) {
        event.put(PodiumNpcEntities.PODIUM_NPC.get(), Mob.createMobAttributes().build());
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        // This is a server-to-client payload. Its receiver is only invoked on the
        // physical client, where the client-only controller is present.
        event.registrar("1").playToClient(MusicControlPayload.TYPE, MusicControlPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        no.bangerfabrikken.blockparty.client.ClientMusicController.handle(payload)));
        event.registrar("1").playToClient(PowerUpVisualPayload.TYPE, PowerUpVisualPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        no.bangerfabrikken.blockparty.client.PowerUpVisualController.handle(payload)));
        event.registrar("1").playToClient(BlockPartyHudPayload.TYPE, BlockPartyHudPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        no.bangerfabrikken.blockparty.client.BlockPartyHudController.handle(payload)));
        event.registrar("1").playToClient(MatchTransitionPayload.TYPE, MatchTransitionPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        no.bangerfabrikken.blockparty.client.MatchTransitionController.handle(payload)));
        event.registrar("1").playToClient(MatchToastPayload.TYPE, MatchToastPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        no.bangerfabrikken.blockparty.client.MatchToastController.handle(payload)));
        event.registrar("1").playToClient(RoundEventIntroPayload.TYPE, RoundEventIntroPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() ->
                        no.bangerfabrikken.blockparty.client.RoundEventIntroController.handle(payload)));
    }

    private void onEntityJoinLevel(EntityJoinLevelEvent event) {
        // Podium NPCs are intentional lobby entities; do not treat them as ambient mobs.
        if (event.getEntity() instanceof no.bangerfabrikken.blockparty.podium.PodiumNpcEntity) return;
        if (!(event.getEntity() instanceof Mob mob) || !(event.getLevel() instanceof ServerLevel serverLevel)) return;
        if (ArenaManager.get().isProtectedMobLocation(serverLevel, mob.getX(), mob.getY(), mob.getZ())) {
            event.setCanceled(true);
        }
    }

    private void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (ArenaManager.get().handleOutOfBoundsDeath(player)) event.setCanceled(true);
    }

    /** Prevent fall damage from Jump Boost and the one-use LEAP BOOST power-up. */
    private void onLivingFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (ArenaManager.get().handleFallDamage(player)) {
            event.setDamageMultiplier(0.0F);
        }
    }

    /** Disable player-versus-player damage anywhere inside a BlockParty lobby or arena. */
    private void onLivingAttack(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (ArenaManager.get().isInsideAnyProtectedArea(victim)
                || ArenaManager.get().isInsideAnyProtectedArea(attacker)) {
            event.setCanceled(true);
        }
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        BlockPartyCommands.register(event.getDispatcher());
    }

    /**
     * While a player is in the BlockParty lobby/session, prevent external
     * teleport shortcuts (including EasyHomes aliases) from bypassing /bp leave.
     * This is server-side, so client keybinds/macros cannot bypass the restriction.
     */
    private void onCommand(CommandEvent event) {
        if (!(event.getParseResults().getContext().getSource().getEntity() instanceof ServerPlayer player)) return;
        no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findArenaForLeave(player);
        if (arena == null) arena = ArenaManager.get().findLobbyArenaFor(player);
        if (arena == null) return;

        // Operators are arena builders: keep the lobby command lock for regular
        // players, but allow OPs to use creative mode and administrative tools.
        if (player.hasPermissions(2)) return;

        String raw = event.getParseResults().getReader().getString().trim();
        String normalized = raw.startsWith("/") ? raw.substring(1).trim() : raw;
        String root = normalized.split("\\s+", 2)[0].toLowerCase(java.util.Locale.ROOT);
        // Even operators must not switch back to Survival/Creative inside a lobby session.
        boolean allowed = root.equals("bp");
        if (!allowed) {
            event.setCanceled(true);
            sendSystemMessage(player, net.minecraft.network.chat.Component.literal(
                    "Kommandoer er deaktivert i BlockParty. Bruk /bp leave eller Redstone Dust for å forlate området.")
                    .withStyle(net.minecraft.ChatFormatting.RED));
        }
    }


    /**
     * Give active BlockParty participants a rank-colored chat name without
     * changing chat formatting for players outside a joined BlockParty session.
     */
    private void onServerChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (ArenaManager.get().findArenaForLeave(player) == null) return;

        PlayerStatsManager.PlayerRecord record = PlayerStatsManager.getRecord(player.getUUID());
        PlayerStatsManager.Rank rank = PlayerStatsManager.getRank(record.points());
        ChatFormatting rankColor = PlayerStatsManager.getRankColor(rank);

        // The opening bracket, rank title and closing bracket deliberately share
        // one style so the complete rank tag is coloured consistently.
        Component rankTag = Component.literal(rank.name()).withStyle(rankColor);
        ChatFormatting survivalNameColor = player.getTeam() == null
                ? ChatFormatting.WHITE : player.getTeam().getColor();
        if (survivalNameColor == ChatFormatting.RESET) survivalNameColor = ChatFormatting.WHITE;
        Component playerName = Component.literal(player.getGameProfile().getName()).withStyle(survivalNameColor);
        MutableComponent formattedMessage = Component.literal(Integer.toString(record.points()))
                .withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(" | ").withStyle(ChatFormatting.DARK_GRAY))
                .append(rankTag)
                .append(Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY))
                .append(playerName)
                .append(Component.literal(" » ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(event.getRawText()).withStyle(ChatFormatting.WHITE));

        // Replace vanilla's <name> message rendering with the requested BlockParty
        // format. broadcastSystemMessage does not re-fire ServerChatEvent.
        event.setCanceled(true);
        player.getServer().getPlayerList().broadcastSystemMessage(formattedMessage, false);
    }

    private void onServerTickPre(ServerTickEvent.Pre event) {
        ServerTelemetrySync.beginTick();
    }

    private void onServerTick(ServerTickEvent.Post event) {
        ArenaManager.get().tick(event.getServer());
        ServerTelemetrySync.tick(event.getServer());
        no.bangerfabrikken.blockparty.arena.LiveProfileSync.tick(event.getServer());
        if (++presenceHeartbeatTicks >= 20 * 30) {
            presenceHeartbeatTicks = 0;
            sendPresenceHeartbeat(event.getServer(), false);
        }
    }

    private void onServerStarted(ServerStartedEvent event) {
        PlayerStatsManager.load(event.getServer());
        AchievementManager.load(event.getServer());
        DailyChallengeManager.load(event.getServer());
        ArenaManager.get().load(event.getServer());
        MusicTrackManager.load(event.getServer());
        Podium2Manager.load(event.getServer());
        ArenaManager.get().refreshLobbyDisplays();
    }

    private void onServerStopping(ServerStoppingEvent event) {
        no.bangerfabrikken.blockparty.arena.LiveProfileSync.shutdown(event.getServer());
        sendPresenceHeartbeat(event.getServer(), true);
        Podium2Manager.save(event.getServer());
        ArenaManager.get().save(event.getServer());
        ArenaManager.get().shutdown(event.getServer());
        PlayerStatsManager.save(event.getServer());
        AchievementManager.save();
        DailyChallengeManager.save();
    }

    private void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack held = player.getItemInHand(event.getHand());
        if (handleLobbyItemInteraction(player, held)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (ArenaManager.get().handleBeaconInteraction(player, event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        // Cotton Picker uses per-player fake white-wool updates. Intercept reveal
        // attempts before the operator/building bypass below.
        if (ArenaManager.get().handleCottonPickerBlockInteraction(player, event.getPos())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        // Operators must be able to place/break blocks and interact with building
        // blocks inside the protected arena. Lobby control items above remain active.
        if (player.hasPermissions(2)) return;

        // Do not let lobby visitors open chests, doors, crafting blocks or other
        // world containers. The hub and voting interfaces use the protected items above.
        if (ArenaManager.get().isInsideAnyProtectedArea(player)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    private void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (handleLobbyItemInteraction(player, event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findArena(player.getUUID());
        if (arena != null && arena.handlePowerupItemInteraction(player, event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private boolean handleLobbyItemInteraction(ServerPlayer player, ItemStack stack) {
        if (no.bangerfabrikken.blockparty.arena.Arena.isHubItem(stack)) {
            no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findLobbyArenaFor(player);
            if (arena != null) arena.openHub(player);
            else sendSystemMessage(player, net.minecraft.network.chat.Component.literal("HUB fungerer i BlockParty-lobbyen.")
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
            return true;
        }

        if (no.bangerfabrikken.blockparty.arena.Arena.isLeaveLobbyItem(stack)) {
            no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findArenaForLeave(player);
            if (arena != null && arena.hasReturnLocation(player.getUUID()) && arena.isLobbyControlPhase()) {
                arena.leave(player, true);
            } else if (arena != null && arena.hasReturnLocation(player.getUUID())) {
                sendSystemMessage(player, net.minecraft.network.chat.Component.literal(
                        "Du kan ikke forlate matchen med lobbykontrollene. Bruk vanlig spillflyt.")
                        .withStyle(net.minecraft.ChatFormatting.RED));
            } else {
                sendSystemMessage(player, net.minecraft.network.chat.Component.literal(
                        "Du er ikke registrert som deltaker i en BlockParty-arena.")
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            }
            return true;
        }

        if (no.bangerfabrikken.blockparty.arena.Arena.isJoinGameItem(stack)) {
            no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findArena(player.getUUID());
            if (arena == null) arena = ArenaManager.get().findLobbyArenaFor(player);
            if (arena == null) {
                sendSystemMessage(player, net.minecraft.network.chat.Component.literal(
                        "Gå til BlockParty-lobbyen og høyreklikk Join-stjernen for å bli med.")
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            } else {
                arena.registerForGame(player);
            }
            return true;
        }

        if (no.bangerfabrikken.blockparty.arena.Arena.isAchievementItem(stack)) {
            no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findArena(player.getUUID());
            if (arena != null) arena.openAchievements(player);
            else sendSystemMessage(player, Component.literal("Achievements fungerer etter at du har meldt deg på i BlockParty.")
                    .withStyle(ChatFormatting.YELLOW));
            return true;
        }

        if (no.bangerfabrikken.blockparty.arena.Arena.isMusicVotingBook(stack)) {
            no.bangerfabrikken.blockparty.arena.Arena arena = ArenaManager.get().findLobbyArenaFor(player);
            if (arena == null) arena = ArenaManager.get().findArena(player.getUUID());
            if (arena != null) {
                arena.openMusicVoting(player);
            } else {
                sendSystemMessage(player, net.minecraft.network.chat.Component.literal(
                        "Musikkboken fungerer i BlockParty-lobbyen.")
                        .withStyle(net.minecraft.ChatFormatting.YELLOW));
            }
            return true;
        }
        return false;
    }

    private void onItemToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;

        ItemStack stack = event.getEntity().getItem();
        no.bangerfabrikken.blockparty.arena.Arena lobbyArena = ArenaManager.get().findLobbyArenaFor(player);
        no.bangerfabrikken.blockparty.arena.Arena matchArena = ArenaManager.get().findArenaForLeave(player);
        boolean inLobby = lobbyArena != null && lobbyArena.hasReturnLocation(player.getUUID());
        boolean inActiveMatch = matchArena != null && matchArena.isMatchParticipant(player);

        // Every item drop is blocked during a joined lobby session. Only the four
        // server-managed controls may exist there, and the next lobby tick restores
        // them to their fixed slots if a client attempts to move/drop one.
        boolean protectedLobbyControl = inLobby;

        boolean concreteDuringMatch = inActiveMatch
                && no.bangerfabrikken.blockparty.util.BlockPartyColors.isConcrete(
                net.minecraft.world.level.block.Block.byItem(stack.getItem()).defaultBlockState());
        // During a match, no inventory item may be dropped. The target block is
        // restored to its fixed slot; any other item is discarded as an invalid item.
        boolean protectedMatchItem = inActiveMatch;

        // Crucially, do not globally protect Nether Stars, Books or Redstone Dust:
        // in survival outside an active lobby/match they must be droppable as normal.
        if (!protectedLobbyControl && !protectedMatchItem) return;

        if (inActiveMatch) {
            if (matchArena.isActiveSpleefPlayer(player) && matchArena.isSpleefShovel(stack)) {
                matchArena.restoreSpleefShovel(player);
            } else if (no.bangerfabrikken.blockparty.arena.Arena.isTargetColorBlock(stack) || concreteDuringMatch) {
                // Keep the target block in its fixed centre hotbar slot, never slot 1.
                matchArena.restoreTossedTargetBlock(player, stack);
            }
            // All other match-time drops (including lobby controls) are discarded.
        } else if (inLobby) {
            lobbyArena.ensureLobbyItems(player);
        }

        event.setCanceled(true);
        event.getEntity().discard();
    }

    private void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        // Count a valid Spleef floor break before the operator bypass. In singleplayer,
        // the host is an operator too, but their Spleef statistics must still work.
        if (ArenaManager.get().handleSpleefBlockBreak(player, event.getPos(), event.getState())) return;
        if (!player.hasPermissions(2) && ArenaManager.get().isInsideAnyProtectedArea(player)) {
            event.setCanceled(true);
        }
    }

    private void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && !player.hasPermissions(2)
                && ArenaManager.get().isInsideAnyProtectedArea(player)) {
            event.setCanceled(true);
        }
    }

    private void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sendPresenceEvent("login", player);
    }

    private void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sendPresenceEvent("logout", player);
            ArenaManager.get().handleLogout(player);
        }
    }

    private static void sendPresenceEvent(String type, ServerPlayer player) {
        JsonObject payload = new JsonObject();
        payload.addProperty("event", type);
        payload.addProperty("uuid", player.getUUID().toString());
        payload.addProperty("name", player.getGameProfile().getName());
        postPresence(payload);
    }

    private static void sendPresenceHeartbeat(net.minecraft.server.MinecraftServer server, boolean stopping) {
        JsonObject payload = new JsonObject();
        payload.addProperty("event", "heartbeat");
        JsonArray players = new JsonArray();
        if (!stopping) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                JsonObject item = new JsonObject();
                item.addProperty("uuid", player.getUUID().toString());
                item.addProperty("name", player.getGameProfile().getName());
                players.add(item);
            }
        }
        payload.add("players", players);
        postPresence(payload);
    }

    private static void postPresence(JsonObject payload) {
        String endpoint = PRESENCE_ENDPOINT;
        String token = System.getenv().getOrDefault("BLOCKPARTY_PRESENCE_TOKEN", "");
        Path configFile = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("blockparty-presence.properties");
        if (Files.isRegularFile(configFile)) {
            Properties properties = new Properties();
            try (InputStream input = Files.newInputStream(configFile)) {
                properties.load(input);
                endpoint = properties.getProperty("endpoint", endpoint).trim();
                token = properties.getProperty("token", token).trim();
            } catch (Exception error) {
                LOGGER.warn("Could not read player presence config: {}", error.getMessage());
            }
        }
        if (token.isBlank()) {
            if (!presenceConfigWarningLogged) {
                LOGGER.warn("Player last-seen sync is disabled. Configure config/blockparty-presence.properties.");
                presenceConfigWarningLogged = true;
            }
            return;
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint)).timeout(Duration.ofSeconds(8))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString())).build();
        PRESENCE_HTTP.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .thenAccept(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        // Presence is a best-effort website integration. Keep HTTP failures
                        // available at DEBUG level without flooding the server console every
                        // heartbeat (currently every 30 seconds).
                        LOGGER.debug("Player presence sync returned HTTP {}", response.statusCode());
                    }
                })
                .exceptionally(error -> {
                    LOGGER.debug("Player presence sync failed: {}", error.getMessage());
                    return null;
                });
    }

}
