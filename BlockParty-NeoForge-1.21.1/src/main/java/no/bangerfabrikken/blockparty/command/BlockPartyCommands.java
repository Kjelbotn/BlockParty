package no.bangerfabrikken.blockparty.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.arguments.EntityArgument;
import no.bangerfabrikken.blockparty.arena.Arena;
import no.bangerfabrikken.blockparty.arena.ArenaGenerator;
import no.bangerfabrikken.blockparty.arena.ArenaManager;
import no.bangerfabrikken.blockparty.arena.PlayerStatsManager;
import no.bangerfabrikken.blockparty.arena.MusicTrackManager;
import no.bangerfabrikken.blockparty.arena.SchematicArenaGenerator;
import no.bangerfabrikken.blockparty.podium.Podium2Manager;

public final class BlockPartyCommands {
    private BlockPartyCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(root("blockparty"));
        dispatcher.register(root("bp"));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> root(String name) {
        return Commands.literal(name)
                .executes(context -> quickJoin(context.getSource()))
                .then(Commands.literal("main").executes(context -> join(context.getSource(), "main")))
                .then(Commands.literal("2xp")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> toggleDoubleXp(context.getSource())))
                .then(Commands.literal("generate")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> generate(context.getSource(), StringArgumentType.getString(context, "id"), ArenaGenerator.DEFAULT_SIZE))
                                .then(Commands.argument("size", IntegerArgumentType.integer(ArenaGenerator.MIN_SIZE, ArenaGenerator.MAX_SIZE))
                                        .executes(context -> generate(context.getSource(), StringArgumentType.getString(context, "id"), IntegerArgumentType.getInteger(context, "size"))))))
                .then(Commands.literal("xmas").executes(context -> join(context.getSource(), "xmas"))
                        .then(Commands.literal("generate").requires(source -> source.hasPermission(2))
                                .executes(context -> generateXmas(context.getSource(), context.getSource().getPlayerOrException())))
                        .then(Commands.literal("repair-floor").requires(source -> source.hasPermission(2))
                                .executes(context -> repairXmasFloor(context.getSource()))))
                .then(Commands.literal("generate-xmas").requires(source -> source.hasPermission(2))
                        .executes(context -> generateXmas(context.getSource(), context.getSource().getPlayerOrException())))
                .then(Commands.literal("arenas")
                        .executes(context -> publicArenaList(context.getSource())))
                .then(Commands.literal("create")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> create(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("pos1")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setCorner(context.getSource(), StringArgumentType.getString(context, "id"), 1))))
                .then(Commands.literal("pos2")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setCorner(context.getSource(), StringArgumentType.getString(context, "id"), 2))))
                .then(Commands.literal("setlobby")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setLobby(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("podium")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("set")
                                .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                                        .executes(context -> setPodium2(context.getSource(), IntegerArgumentType.getInteger(context, "slot")))))
                        .then(Commands.literal("paste")
                                .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                                        .executes(context -> pastePodium2(context.getSource(), IntegerArgumentType.getInteger(context, "slot")))))
                        .then(Commands.literal("text")
                                .then(Commands.literal("set")
                                        .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                                                .executes(context -> setPodium2Text(context.getSource(), IntegerArgumentType.getInteger(context, "slot")))))
                                .then(Commands.literal("clear")
                                        .then(Commands.argument("slot", IntegerArgumentType.integer(1, 3))
                                                .executes(context -> clearPodium2Text(context.getSource(), IntegerArgumentType.getInteger(context, "slot")))))))
                .then(Commands.literal("region1")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setRegionCorner(context.getSource(), StringArgumentType.getString(context, "id"), 1))))
                .then(Commands.literal("region2")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setRegionCorner(context.getSource(), StringArgumentType.getString(context, "id"), 2))))
                .then(Commands.literal("ring1")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setColorRingCorner(context.getSource(), StringArgumentType.getString(context, "id"), 1))))
                .then(Commands.literal("ring2")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setColorRingCorner(context.getSource(), StringArgumentType.getString(context, "id"), 2))))
                .then(Commands.literal("set-spectator")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> setSpectatorSpawn(context.getSource(),
                                        StringArgumentType.getString(context, "id"), null))
                                .then(Commands.argument("direction", StringArgumentType.word())
                                        .executes(context -> setSpectatorSpawn(context.getSource(),
                                                StringArgumentType.getString(context, "id"), StringArgumentType.getString(context, "direction"))))))
                .then(Commands.literal("paste-leaderboard")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> pasteLeaderboard(context.getSource(), StringArgumentType.getString(context, "id"), null))
                                .then(Commands.argument("direction", StringArgumentType.word())
                                        .executes(context -> pasteLeaderboard(context.getSource(),
                                                StringArgumentType.getString(context, "id"), StringArgumentType.getString(context, "direction"))))))
                .then(Commands.literal("paste-lobby-screen")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> pasteLobbyScreen(context.getSource(), StringArgumentType.getString(context, "id"), null))
                                .then(Commands.argument("direction", StringArgumentType.word())
                                        .executes(context -> pasteLobbyScreen(context.getSource(),
                                                StringArgumentType.getString(context, "id"), StringArgumentType.getString(context, "direction"))))))
                .then(Commands.literal("paste-arena-text")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> pasteArenaText(context.getSource(), StringArgumentType.getString(context, "id"), null))
                                .then(Commands.argument("direction", StringArgumentType.word())
                                        .executes(context -> pasteArenaText(context.getSource(),
                                                StringArgumentType.getString(context, "id"), StringArgumentType.getString(context, "direction"))))))
                .then(Commands.literal("clear-arena-text")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> clearDisplay(context.getSource(), StringArgumentType.getString(context, "id"), "arena"))))
                .then(Commands.literal("clear-lobby-screen")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> clearDisplay(context.getSource(), StringArgumentType.getString(context, "id"), "lobby"))))
                .then(Commands.literal("clear-leaderboard")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> clearDisplay(context.getSource(), StringArgumentType.getString(context, "id"), "leaderboard"))))
                .then(Commands.literal("join")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> join(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("leave")
                        .executes(context -> leave(context.getSource())))
                .then(Commands.literal("solo")
                        .executes(context -> solo(context.getSource())))
                .then(Commands.literal("start")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> start(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("debug")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> debug(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("forcestart")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> forceStart(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("stop")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> stop(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("remove")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> remove(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("demolish")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> demolish(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("list")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> list(context.getSource())))
                .then(Commands.literal("status")
                        .then(Commands.argument("id", StringArgumentType.word())
                                .executes(context -> status(context.getSource(), StringArgumentType.getString(context, "id")))))
                .then(Commands.literal("leaderboard").executes(context -> leaderboard(context.getSource())))
                .then(Commands.literal("statsreset")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(context -> resetStats(context.getSource(),
                                        StringArgumentType.getString(context, "player")))))
                .then(Commands.literal("points")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("add")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000000))
                                        .executes(context -> adjustPoints(context.getSource(), null, IntegerArgumentType.getInteger(context, "amount")))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(context -> adjustPoints(context.getSource(), EntityArgument.getPlayer(context, "player"), IntegerArgumentType.getInteger(context, "amount"))))))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 1000000))
                                        .executes(context -> adjustPoints(context.getSource(), null, -IntegerArgumentType.getInteger(context, "amount")))
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(context -> adjustPoints(context.getSource(), EntityArgument.getPlayer(context, "player"), -IntegerArgumentType.getInteger(context, "amount")))))))
                .then(Commands.literal("rank").executes(context -> rank(context.getSource())))
                .then(Commands.literal("ranklist").executes(context -> rankList(context.getSource())))
                .then(Commands.literal("profile").executes(context -> rank(context.getSource())))
                .then(Commands.literal("vote")
                        .then(Commands.argument("track", StringArgumentType.word())
                                .executes(context -> vote(context.getSource(), StringArgumentType.getString(context, "track")))))
                .then(Commands.literal("music")
                        .then(Commands.literal("reload")
                                .requires(source -> source.hasPermission(2))
                                .executes(context -> reloadMusic(context.getSource()))))
                .then(Commands.literal("help").executes(context -> help(context.getSource())));
    }

    private static int toggleDoubleXp(CommandSourceStack source) {
        boolean enabled = PlayerStatsManager.toggleDoubleXp(source.getServer());
        Component message = enabled
                ? Component.literal("2XP EVENT AKTIVERT! Alle opptjente BlockParty-rundepoeng dobles.")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                : Component.literal("2XP EVENT DEAKTIVERT. Vanlige BlockParty-poeng er tilbake.")
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
        source.getServer().getPlayerList().broadcastSystemMessage(message, false);
        return 1;
    }

    private static int quickJoin(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (containerId, inventory, viewer) -> new no.bangerfabrikken.blockparty.arena.MapSelectionMenu(
                        containerId, inventory, (ServerPlayer) viewer),
                Component.literal("Velg BlockParty-kart")));
        return 1;
    }

    private static int generate(CommandSourceStack source, String id, int size) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if ("xmas".equalsIgnoreCase(id)) return generateXmas(source, player);
        if (!id.toLowerCase(java.util.Locale.ROOT).matches("[a-z0-9_-]{1,32}")) {
            source.sendFailure(Component.literal("Arena-ID må inneholde 1–32 tegn: a-z, 0-9, _ eller -."));
            return 0;
        }

        ArenaManager manager = ArenaManager.get();
        Arena existing = manager.get(id);
        if (existing != null) {
            source.sendFailure(Component.literal("Arenaen '" + id + "' finnes allerede. For å beskytte dekorasjonene dine kan en registrert arena ikke genereres på nytt. En vanlig BlockParty-oppdatering krever ikke regenerering. /bp demolish " + id + " sletter hele området, inkludert egne bygg og dekorasjoner."));
            return 0;
        }

        try {
            source.sendSuccess(() -> Component.literal("Bygger BlockParty-stadion på " + size + " x " + size + " blokker ...").withStyle(ChatFormatting.YELLOW), true);
            ArenaGenerator.Result layout = ArenaGenerator.generate(player.serverLevel(), player.blockPosition(), size);
            if (existing != null) manager.remove(id);

            Arena arena = manager.create(id, player);
            arena.setCorner(1, layout.firstCorner());
            arena.setCorner(2, layout.secondCorner());
            arena.setDisplayCenter(layout.displayCenter());
            arena.setLobby(player.serverLevel(), layout.lobbyX(), layout.lobbyY(), layout.lobbyZ(), layout.lobbyYaw(), layout.lobbyPitch());
            manager.save(source.getServer());
            player.teleportTo(player.serverLevel(), layout.lobbyX(), layout.lobbyY(), layout.lobbyZ(), layout.lobbyYaw(), layout.lobbyPitch());
            arena.ensureLobbyItems(player);

            source.sendSuccess(() -> Component.literal("Ferdig! Arena '" + id + "' er generert. Høyreklikk den turkise Nether Star i hotbaren for å bli med; bruk boken for musikkavstemning.")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            source.sendSuccess(() -> Component.literal("Obs: Generatoren bygger over området rundt deg. Velg et åpent område uten bygninger du vil beholde." )
                    .withStyle(ChatFormatting.GRAY), false);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            source.sendFailure(Component.literal("Kunne ikke generere arenaen: " + exception.getMessage()));
            return 0;
        }
    }


    private static int repairXmasFloor(CommandSourceStack source) throws CommandSyntaxException {
        Arena arena = ArenaManager.get().get("xmas");
        if (arena == null || arena.getPos1() == null || arena.getPos2() == null) {
            source.sendFailure(Component.literal("Fant ikke en ferdig konfigurert Xmas-arena. Reparasjonen endrer ingenting."));
            return 0;
        }
        if (arena.getLevel() != source.getLevel()) {
            source.sendFailure(Component.literal("Du må stå i samme dimensjon som Xmas-arenaen."));
            return 0;
        }
        if (arena.isRunning() || arena.getPlayerCount() > 0) {
            source.sendFailure(Component.literal("Tøm og stopp Xmas-arenaen før gulvet repareres."));
            return 0;
        }
        BlockPos a = arena.getPos1();
        BlockPos b = arena.getPos2();
        if (a.getY() != b.getY()
                || Math.abs(a.getX() - b.getX()) + 1 != 40
                || Math.abs(a.getZ() - b.getZ()) + 1 != 40) {
            source.sendFailure(Component.literal("Xmas-arenaens registrerte gulv er ikke nøyaktig 40x40. Ingen blokker ble endret."));
            return 0;
        }
        BlockPos first = new BlockPos(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()));
        try {
            SchematicArenaGenerator.repairXmasBlockPartyFloor(arena.getLevel(), first);
            source.sendSuccess(() -> Component.literal("Xmas-gulvet er reparert! Kun de 40x40 gulvblokkene ble endret; resten av arenaen er urørt.")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            source.sendFailure(Component.literal("Kunne ikke reparere Xmas-gulvet: " + exception.getMessage()));
            return 0;
        }
    }

    private static int generateXmas(CommandSourceStack source, ServerPlayer player) {
        ArenaManager manager = ArenaManager.get();
        Arena existing = manager.get("xmas");
        if (existing != null) {
            source.sendFailure(Component.literal("Xmas-arenaen finnes allerede. For å beskytte dekorasjonene dine kan den ikke genereres på nytt. En vanlig BlockParty-oppdatering krever ikke regenerering. /bp demolish xmas sletter hele området, inkludert egne bygg og dekorasjoner."));
            return 0;
        }
        try {
            source.sendSuccess(() -> Component.literal("Genererer BlockParty Xmas ...").withStyle(ChatFormatting.YELLOW), true);
            SchematicArenaGenerator.Result layout = SchematicArenaGenerator.generate(player.serverLevel(), player.blockPosition());
            if (existing != null) manager.remove("xmas");
            Arena arena = manager.create("xmas", player);
            arena.setCorner(1, layout.floorFirst());
            arena.setCorner(2, layout.floorSecond());
            arena.setTargetDisplay(layout.displayCenter(), layout.displayYaw());
            arena.setLobbyScreen(layout.lobbyScreenCenter(), layout.lobbyScreenYaw());
            arena.setLobby(player.serverLevel(), layout.lobbyX(), layout.lobbyY(), layout.lobbyZ(), layout.lobbyYaw(), layout.lobbyPitch());
            manager.save(source.getServer());
            player.teleportTo(player.serverLevel(), layout.lobbyX(), layout.lobbyY(), layout.lobbyZ(), layout.lobbyYaw(), layout.lobbyPitch());
            arena.ensureLobbyItems(player);
            source.sendSuccess(() -> Component.literal("Xmas er generert! Bruk /bp xmas for å gå inn.").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            return 1;
        } catch (Exception exception) {
            source.sendFailure(Component.literal("Kunne ikke generere Xmas: " + exception.getMessage()));
            return 0;
        }
    }

    private static int publicArenaList(CommandSourceStack source) {
        var arenas = ArenaManager.get().getAll();
        if (arenas.isEmpty()) {
            source.sendSuccess(() -> Component.literal("Det finnes ingen BlockParty-arenaer ennå."), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("Tilgjengelige BlockParty-arenaer:").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        for (Arena arena : arenas) {
            source.sendSuccess(() -> Component.literal("• " + arena.getId() + " — bruk /bp join " + arena.getId())
                    .withStyle(ChatFormatting.AQUA), false);
        }
        return 1;
    }

    private static int create(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        try {
            Arena arena = ArenaManager.get().create(id, player);
            arena.setManuallyConfigured(true);
            ArenaManager.get().save(source.getServer());
            source.sendSuccess(() -> Component.literal("Opprettet arena '" + arena.getId() + "'. For automatisk bygging: /bp generate " + id + " 40.").withStyle(ChatFormatting.GREEN), true);
        } catch (IllegalArgumentException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
        }
        return 1;
    }

    private static int setCorner(CommandSourceStack source, String id, int corner) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0) {
            source.sendFailure(Component.literal("Tøm arenaen for spillere før du endrer gulvoppsettet."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Du må velge begge hjørnene i samme dimensjon som arenaen ble opprettet i."));
            return 0;
        }
        BlockPos floorBlock = player.blockPosition().below();
        if (corner == 1 && arena.getPos2() != null && arena.getPos2().getY() != floorBlock.getY()) {
            source.sendFailure(Component.literal("Hjørnene må være på samme Y-høyde."));
            return 0;
        }
        if (corner == 2 && arena.getPos1() != null && arena.getPos1().getY() != floorBlock.getY()) {
            source.sendFailure(Component.literal("Hjørnene må være på samme Y-høyde."));
            return 0;
        }
        arena.setCorner(corner, floorBlock);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Pos" + corner + " for '" + id + "' satt til " + floorBlock.toShortString() + ".").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setLobby(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0) {
            source.sendFailure(Component.literal("Tøm arenaen for spillere før du endrer lobbyspawn."));
            return 0;
        }
        if ((arena.getPos1() != null || arena.getPos2() != null) && arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Lobbyen må være i samme dimensjon som gulvet."));
            return 0;
        }
        arena.setLobby(player);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Lobbyspawn for '" + id + "' er oppdatert.").withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setPodium2(CommandSourceStack source, int slot) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        try {
            Podium2Manager.setSlot(source.getServer(), player, slot);
            source.sendSuccess(() -> Component.literal("Podium2 plass " + slot + " er lagret.").withStyle(ChatFormatting.GREEN), true);
            return 1;
        } catch (IllegalArgumentException ex) {
            source.sendFailure(Component.literal(ex.getMessage()));
            return 0;
        }
    }

    private static int clearPodium2Text(CommandSourceStack source, int slot) {
        try {
            Podium2Manager.clearTextPosition(source.getServer(), slot);
            source.sendSuccess(() -> Component.literal("Teksten for podiumplass " + slot + " er fjernet. NPC-en er beholdt.").withStyle(ChatFormatting.GREEN), true);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            source.sendFailure(Component.literal(ex.getMessage()));
            return 0;
        }
    }

    private static int setPodium2Text(CommandSourceStack source, int slot) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        try {
            Podium2Manager.setTextPosition(source.getServer(), player, slot);
            source.sendSuccess(() -> Component.literal("Tekstposisjon for podiumplass " + slot + " er lagret (begge linjene).").withStyle(ChatFormatting.GREEN), true);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            source.sendFailure(Component.literal(ex.getMessage()));
            return 0;
        }
    }

    private static int pastePodium2(CommandSourceStack source, int slot) {
        try {
            Podium2Manager.paste(source.getServer(), slot);
            source.sendSuccess(() -> Component.literal("Podium2 plass " + slot + " er oppdatert.").withStyle(ChatFormatting.GREEN), true);
            return 1;
        } catch (IllegalArgumentException | IllegalStateException ex) {
            source.sendFailure(Component.literal(ex.getMessage()));
            return 0;
        }
    }

    private static int setPodium(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm lobbyen før du flytter vinnerpodiet."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Podiet må plasseres i samme dimensjon som arenaen."));
            return 0;
        }
        BlockPos feet = player.blockPosition();
        if (!player.serverLevel().getBlockState(feet).getCollisionShape(player.serverLevel(), feet).isEmpty()
                || !player.serverLevel().getBlockState(feet.above()).getCollisionShape(player.serverLevel(), feet.above()).isEmpty()
                || !player.serverLevel().getBlockState(feet.below()).isFaceSturdy(player.serverLevel(), feet.below(), Direction.UP)) {
            source.sendFailure(Component.literal("Stå på et solid gulv med to frie blokker over deg. Podiet bygges rundt føttene dine."));
            return 0;
        }
        arena.setPodiumCenter(feet);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Vinnerpodiet for '" + id + "' er nå plassert ved "
                + feet.toShortString() + ". Podiet og vinnernes plassering følger denne posisjonen.")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static int setRegionCorner(CommandSourceStack source, String id, int corner) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm den for spillere før du endrer områdegrensene."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Områdegrensene må settes i samme dimensjon som arenaen."));
            return 0;
        }
        BlockPos position = player.blockPosition();
        BlockPos other = corner == 1 ? arena.getRegionPos2() : arena.getRegionPos1();
        if (other != null && (other.getX() == position.getX() && other.getY() == position.getY()
                && other.getZ() == position.getZ())) {
            source.sendFailure(Component.literal("De to områdehjørnene kan ikke være samme blokk."));
            return 0;
        }
        arena.setRegionCorner(corner, position);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Område-pos" + corner + " for '" + id + "' satt til "
                + position.toShortString() + ". Området mellom region1 og region2 dekker nå arena og lobby.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setColorRingCorner(CommandSourceStack source, String id, int corner) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm den for spillere før du endrer fargeringen."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Fargeringen må settes i samme dimensjon som arenaen."));
            return 0;
        }
        BlockPos position = player.blockPosition();
        BlockPos other = corner == 1 ? arena.getColorRingPos2() : arena.getColorRingPos1();
        if (other != null && other.equals(position)) {
            source.sendFailure(Component.literal("De to hjørnene for fargeringen kan ikke være samme blokk."));
            return 0;
        }
        arena.setColorRingCorner(corner, position);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Fargering-pos" + corner + " for '" + id + "' satt til "
                + position.toShortString() + ". Bare hvite concreteblokker i dette området skifter til rundens målfarge.")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setSpectatorSpawn(CommandSourceStack source, String id, String direction) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm den for spillere før du endrer spectator-spawn."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Spectator-spawn må være i samme dimensjon som arenaen."));
            return 0;
        }
        BlockPos feet = player.blockPosition();
        if (!player.serverLevel().getBlockState(feet).getCollisionShape(player.serverLevel(), feet).isEmpty()
                || !player.serverLevel().getBlockState(feet.above()).getCollisionShape(player.serverLevel(), feet.above()).isEmpty()
                || !player.serverLevel().getBlockState(feet.below()).isFaceSturdy(player.serverLevel(), feet.below(), Direction.UP)) {
            source.sendFailure(Component.literal("Du må stå på et solid gulv med to frie blokker over deg."));
            return 0;
        }
        Float yaw = displayYaw(player, direction, source);
        if (yaw == null) return 0;
        arena.setSpectatorSpawn(feet, yaw);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Spectator-spawn for '" + id + "' satt til "
                + feet.toShortString() + ", vendt " + directionName(yaw) + ". Eliminerte spillere havner her.")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static int pasteLeaderboard(CommandSourceStack source, String id, String direction) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm lobbyen før du flytter leaderboardet."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Leaderboardet må plasseres i samme dimensjon som arenaen."));
            return 0;
        }
        Float yaw = displayYaw(player, direction, source);
        if (yaw == null) return 0;
        arena.setLeaderboard(player.blockPosition(), yaw);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Leaderboardet for '" + id
                + "' er plassert her, vendt " + directionName(yaw) + ".")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static int pasteLobbyScreen(CommandSourceStack source, String id, String direction) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm lobbyen før du flytter voting-/leaderboard-skjermen."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Skjermen må plasseres i samme dimensjon som arenaen."));
            return 0;
        }
        Float yaw = displayYaw(player, direction, source);
        if (yaw == null) return 0;
        arena.setLobbyScreen(player.blockPosition(), yaw);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Voting- og leaderboard-skjermen for '" + id
                + "' er plassert her, vendt " + directionName(yaw) + ".")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static int pasteArenaText(CommandSourceStack source, String id, String direction) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm den for spillere før du flytter arena-displayet."));
            return 0;
        }
        if (arena.getLevel() != player.serverLevel()) {
            source.sendFailure(Component.literal("Arena-displayet må plasseres i samme dimensjon som arenaen."));
            return 0;
        }
        Float yaw = displayYaw(player, direction, source);
        if (yaw == null) return 0;
        arena.setTargetDisplay(player.blockPosition(), yaw);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("Arenaens farge-/rundedisplay for '" + id
                + "' er plassert her, vendt " + directionName(yaw) + ".")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static int clearDisplay(CommandSourceStack source, String id, String type) throws CommandSyntaxException {
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Stopp arenaen og tøm lobbyen før du fjerner et display."));
            return 0;
        }
        if (arena.getLevel() != source.getLevel()) {
            source.sendFailure(Component.literal("Du må stå i samme dimensjon som arenaen."));
            return 0;
        }
        switch (type) {
            case "arena" -> arena.clearTargetDisplay();
            case "lobby" -> arena.clearLobbyScreen();
            case "leaderboard" -> arena.clearLeaderboard();
            default -> { return 0; }
        }
        ArenaManager.get().save(source.getServer());
        String label = switch (type) {
            case "arena" -> "Arena-tekst";
            case "lobby" -> "Lobby-skjerm";
            default -> "Leaderboard";
        };
        source.sendSuccess(() -> Component.literal(label + " for '" + id + "' er fjernet, og plasseringen er nullstilt.")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static Float displayYaw(ServerPlayer player, String direction, CommandSourceStack source) {
        if (direction == null) return Math.round(player.getYRot() / 90.0F) * 90.0F;
        return switch (direction.toLowerCase(java.util.Locale.ROOT)) {
            case "north", "nord" -> 180.0F;
            case "south", "sør", "sor" -> 0.0F;
            case "east", "øst", "ost" -> -90.0F;
            case "west", "vest" -> 90.0F;
            default -> {
                source.sendFailure(Component.literal("Retning må være north, south, east eller west (nord, sør, øst, vest)."));
                yield null;
            }
        };
    }

    private static String directionName(float yaw) {
        float normalized = ((yaw % 360.0F) + 360.0F) % 360.0F;
        if (normalized >= 315.0F || normalized < 45.0F) return "sør";
        if (normalized < 135.0F) return "vest";
        if (normalized < 225.0F) return "nord";
        return "øst";
    }

    private static int join(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        Arena current = ArenaManager.get().findArena(player.getUUID());
        if (current != null && current != arena) current.leave(player, true);
        arena.join(player);
        return 1;
    }

    private static int leave(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = ArenaManager.get().findArenaForLeave(player);
        if (arena == null) {
            source.sendFailure(Component.literal("Fant ingen aktiv BlockParty-økt i nærheten. Hvis du fortsatt sitter fast, kontakt en administrator."));
            return 0;
        }
        arena.leave(player, true);
        return 1;
    }

    private static int solo(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = ArenaManager.get().findArena(player.getUUID());
        if (arena == null) {
            source.sendFailure(Component.literal("Du må først melde deg på en BlockParty-lobby før du kan starte Solo Mode."));
            return 0;
        }
        try {
            arena.startSolo(player);
            source.sendSuccess(() -> Component.literal("Solo Mode startet! Lykke til – overlev alle rundene!")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            return 1;
        } catch (IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int start(CommandSourceStack source, String id) {
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() < Arena.MIN_PLAYERS) {
            source.sendFailure(Component.literal("Vanlig start krever minst 2 spillere. Bruk /bp forcestart " + id + " for å teste alene."));
            return 0;
        }
        try {
            arena.start(source.getServer());
            source.sendSuccess(() -> Component.literal("Startet BlockParty-arenaen '" + id + "'.").withStyle(ChatFormatting.GREEN), true);
        } catch (IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
        }
        return 1;
    }

    private static int debug(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer controller = source.getPlayerOrException();
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (!arena.containsPlayer(controller.getUUID())) {
            source.sendFailure(Component.literal("Bli med i lobbyen først med /bp join " + id + ", og stem på ønsket låt før du starter Debug Mode."));
            return 0;
        }
        try {
            arena.startDebug(source.getServer(), controller);
            source.sendSuccess(() -> Component.literal("Debug Mode startet i arenaen \"" + id + "\". Du blir værende i lobbyen; matchen kjører uten dansere.").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), true);
            return 1;
        } catch (IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int forceStart(CommandSourceStack source, String id) {
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() != 1) {
            source.sendFailure(Component.literal("Force-start er ment for solo-testing og krever nøyaktig én påmeldt spiller."));
            return 0;
        }
        try {
            arena.start(source.getServer());
            source.sendSuccess(() -> Component.literal("Solo-test startet for arena '" + id + "'.").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            return 1;
        } catch (IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int stop(CommandSourceStack source, String id) {
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        arena.stop(source.getServer());
        source.sendSuccess(() -> Component.literal("Stoppet arenaen '" + id + "'.").withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int demolish(CommandSourceStack source, String id) {
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        if (arena.getPlayerCount() > 0 || arena.isRunning()) {
            source.sendFailure(Component.literal("Arenaen må være tom og spillet må være stoppet før den kan pakkes ned."));
            return 0;
        }
        if (arena.getPos1() == null || arena.getPos2() == null) {
            source.sendFailure(Component.literal("Arenaen har ingen generert stadionflate å rive."));
            return 0;
        }
        try {
            if ("xmas".equalsIgnoreCase(id)) SchematicArenaGenerator.demolish(arena.getLevel(), arena.getPos1());
            else ArenaGenerator.demolish(arena.getLevel(), arena.getPos1(), arena.getPos2(), arena.getLobbyX(), arena.getLobbyZ());
        } catch (Exception exception) {
            source.sendFailure(Component.literal("Kunne ikke rive hele arenaen: " + exception.getMessage()));
            return 0;
        }
        ArenaManager.get().remove(id);
        ArenaManager.get().save(source.getServer());
        source.sendSuccess(() -> Component.literal("BlockParty-arenaen '" + id + "' er revet og fjernet fra listen.").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        source.sendSuccess(() -> Component.literal("Merk: Området tømmes til luft. Terreng som ble overskrevet ved generering kan ikke gjenopprettes automatisk." ).withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int remove(CommandSourceStack source, String id) {
        try {
            boolean removed = ArenaManager.get().remove(id);
            if (!removed) {
                source.sendFailure(Component.literal("Fant ikke arenaen '" + id + "'."));
                return 0;
            }
            ArenaManager.get().save(source.getServer());
            source.sendSuccess(() -> Component.literal("Fjernet arenaen '" + id + "'.").withStyle(ChatFormatting.GREEN), true);
            return 1;
        } catch (IllegalStateException exception) {
            source.sendFailure(Component.literal(exception.getMessage()));
            return 0;
        }
    }

    private static int list(CommandSourceStack source) {
        if (ArenaManager.get().getAll().isEmpty()) {
            source.sendSuccess(() -> Component.literal("Ingen BlockParty-arenaer er opprettet ennå."), false);
            return 1;
        }
        for (Arena arena : ArenaManager.get().getAll()) source.sendSuccess(() -> Component.literal(arena.getStatusText()), false);
        return 1;
    }

    private static int status(CommandSourceStack source, String id) {
        Arena arena = getArena(source, id);
        if (arena == null) return 0;
        source.sendSuccess(() -> Component.literal(arena.getStatusText()), false);
        return 1;
    }

    private static int adjustPoints(CommandSourceStack source, ServerPlayer target, int amount) throws CommandSyntaxException {
        if (target == null) target = source.getPlayerOrException();
        final ServerPlayer recipient = target;
        if (amount > 0) {
            PlayerStatsManager.addPoints(source.getServer(), recipient, amount);
        } else if (!PlayerStatsManager.spendPoints(source.getServer(), recipient, -amount)) {
            source.sendFailure(Component.literal(recipient.getGameProfile().getName() + " har ikke nok poeng å trekke fra."));
            return 0;
        }
        int balance = PlayerStatsManager.getRecord(recipient.getUUID()).points();
        String action = amount > 0 ? "Ga " + amount : "Trakk fra " + (-amount);
        source.sendSuccess(() -> Component.literal(action + " BlockParty-poeng " + (amount > 0 ? "til " : "fra ")
                + recipient.getGameProfile().getName() + ". Ny saldo: " + balance + " poeng.")
                .withStyle(amount > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int resetStats(CommandSourceStack source, String playerName) {
        if (!PlayerStatsManager.resetByName(source.getServer(), playerName)) {
            source.sendFailure(Component.literal("Fant ingen BlockParty-statistikk for spilleren '" + playerName + "'."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("BlockParty-statistikken til " + playerName
                + " er nullstilt: poeng, win streak, best win streak, personlig rekord, seire og MVP-priser.")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return 1;
    }

    private static int leaderboard(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerStatsManager.sendLeaderboard(player);
        return 1;
    }

    private static int rank(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerStatsManager.sendPlayerRank(player);
        return 1;
    }

    private static int rankList(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        PlayerStatsManager.sendRankList(player);
        return 1;
    }

    private static int vote(CommandSourceStack source, String trackId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        Arena arena = ArenaManager.get().findLobbyArenaFor(player);
        if (arena == null) arena = ArenaManager.get().findArena(player.getUUID());
        if (arena == null) {
            source.sendFailure(Component.literal("Du må stå i en åpen BlockParty-lobby for å stemme."));
            return 0;
        }
        return arena.voteMusic(player, trackId) ? 1 : 0;
    }

    private static int reloadMusic(CommandSourceStack source) {
        MusicTrackManager.load(source.getServer());
        ArenaManager.get().refreshLobbyDisplays();
        int loaded = MusicTrackManager.getTracks().size();
        source.sendSuccess(() -> Component.literal("Lastet inn " + loaded + " BlockParty-sanger fra blockparty-music.properties.")
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return loaded;
    }

    private static int help(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("BlockParty-kommandoer:").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        source.sendSuccess(() -> Component.literal("/bp generate <id> [størrelse] – bygg en ny Classic-arena | /bp xmas generate – bygg en ny Xmas-arena (admin)"), false);
        source.sendSuccess(() -> Component.literal("Eksisterende arenaer regenereres ikke, slik at egne dekorasjoner bevares. /bp demolish <id> sletter hele området permanent."), false);
        source.sendSuccess(() -> Component.literal("/bp – åpne kartvelgeren | /bp main eller /bp xmas – gå direkte til en lobby | /bp join <id> – velg arena"), false);
        source.sendSuccess(() -> Component.literal("/bp 2xp – slå 2XP-event av/på (admin). Dobler poeng fra overlevde runder og lagres ved omstart."), false);
        source.sendSuccess(() -> Component.literal("/bp create <id> – opprett en tom, manuelt konfigurert arena"), false);
        source.sendSuccess(() -> Component.literal("/bp pos1 <id> og /bp pos2 <id> – velg gulvets motsatte hjørner"), false);
        source.sendSuccess(() -> Component.literal("/bp region1 <id> og /bp region2 <id> – avgrens hele arenaen og lobbyen"), false);
        source.sendSuccess(() -> Component.literal("/bp ring1 <id> og /bp ring2 <id> – marker området rundt den hvite fargeringen"), false);
        source.sendSuccess(() -> Component.literal("/bp setlobby <id> – sett lobbyens spawnpunkt der du står"), false);
        source.sendSuccess(() -> Component.literal("/bp podium set <1|2|3> – lagre Podium2-plass der du står | /bp podium paste <1|2|3> – oppdater resultatet"), false);
        source.sendSuccess(() -> Component.literal("/bp set-spectator <id> [north|south|east|west] – sett hvor eliminerte spillere havner"), false);
        source.sendSuccess(() -> Component.literal("/bp paste-leaderboard <id> [north|south|east|west] – plasser topplisten og kommandopanelet"), false);
        source.sendSuccess(() -> Component.literal("/bp paste-lobby-screen <id> [north|south|east|west] – plasser musikkavstemningen"), false);
        source.sendSuccess(() -> Component.literal("/bp paste-arena-text <id> [north|south|east|west] – plasser farge-/rundedisplayet"), false);
        source.sendSuccess(() -> Component.literal("Høyreklikk Nether Star i hotbar-plass 5 for å melde deg på. /bp join <id> er fortsatt tilgjengelig som reserve."), false);
        source.sendSuccess(() -> Component.literal("Høyreklikk Magma Cream (Stem på en sang!) for å stemme | Høyreklikk Slime Ball (Forlat BlockParty) eller bruk /bp leave for å dra."), false);
        source.sendSuccess(() -> Component.literal("/bp start <id> – start manuelt | /bp forcestart <id> – admin solo-test | /bp debug <id> – kjør en tom testmatch fra lobbyen | /bp stop <id> – stopp"), false);
        source.sendSuccess(() -> Component.literal("Alle matcher har opptil 25 runder. Rundetiden blir kortere utover i matchen."), false);
        source.sendSuccess(() -> Component.literal("/bp list – vis arenaer | /bp status <id> – vis status"), false);
        source.sendSuccess(() -> Component.literal("/bp leaderboard – se topp 5 | /bp rank – spillerprofil | /bp ranklist – alle ranker og poengkrav"), false);
        source.sendSuccess(() -> Component.literal("/bp points add <antall> [spiller] | /bp points remove <antall> [spiller] – gi eller trekk fra poeng (OP)"), false);
        source.sendSuccess(() -> Component.literal("/bp statsreset <navn> – nullstill en spillers BlockParty-statistikk (admin)"), false);
        source.sendSuccess(() -> Component.literal("Automatisk nedtelling starter når minst to påmeldte spillere har stemt på en sang. /bp start <id> starter manuelt."), false);
        source.sendSuccess(() -> Component.literal("/bp music reload – last inn egendefinert spilleliste (admin)"), false);
        return 1;
    }

    private static Arena getArena(CommandSourceStack source, String id) {
        Arena arena = ArenaManager.get().get(id);
        if (arena == null) source.sendFailure(Component.literal("Fant ikke BlockParty-arenaen '" + id + "'. Bruk /bp list."));
        return arena;
    }
}
