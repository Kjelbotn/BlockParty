package no.bangerfabrikken.blockparty.podium;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.authlib.GameProfile;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.arena.PlayerStatsManager;
import no.bangerfabrikken.blockparty.util.BlockPartyText;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

/** Independent second-generation podium state; it never reads legacy podium data. */
public final class Podium2Manager {
    private static final String FILE_NAME = "blockparty-podium2.properties";
    private static final String TAG_PREFIX = "blockparty_podium2_";
    private static final Slot[] SLOTS = {new Slot(), new Slot(), new Slot()};
    private static final UUID[] RESULT_IDS = new UUID[3];

    private Podium2Manager() {}
    private static final class Slot { String dimension; BlockPos floor; String textDimension; double textX, textY, textZ; boolean textSet; }

    public static synchronized void load(MinecraftServer server) {
        for (Slot slot : SLOTS) { slot.dimension = null; slot.floor = null; }
        Properties p = new Properties();
        Path file = file(server);
        if (!Files.exists(file)) return;
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
            for (int i = 0; i < 3; i++) {
                String prefix = "slot." + (i + 1) + ".";
                String dim = p.getProperty(prefix + "dimension", "");
                String pos = p.getProperty(prefix + "floor", "");
                if (dim.isBlank() || pos.isBlank()) continue;
                String[] xyz = pos.split(",");
                if (xyz.length != 3) continue;
                SLOTS[i].dimension = dim;
                SLOTS[i].floor = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
                String textDimension = p.getProperty(prefix + "textDimension", "");
                if (!textDimension.isBlank()) {
                    SLOTS[i].textDimension = textDimension;
                    SLOTS[i].textX = Double.parseDouble(p.getProperty(prefix + "textX", "0"));
                    SLOTS[i].textY = Double.parseDouble(p.getProperty(prefix + "textY", "0"));
                    SLOTS[i].textZ = Double.parseDouble(p.getProperty(prefix + "textZ", "0"));
                    SLOTS[i].textSet = true;
                }
                String result = p.getProperty("result." + (i + 1), "");
                if (!result.isBlank()) { try { RESULT_IDS[i] = UUID.fromString(result); } catch (IllegalArgumentException ignored) { RESULT_IDS[i] = null; } }
            }
        } catch (Exception ex) { BlockPartyMod.LOGGER.error("Could not load Podium2 configuration.", ex); }
        for (int i = 0; i < 3; i++) {
            ServerLevel level = findLevel(server, SLOTS[i].dimension);
            if (level != null) refreshSlot(level, i);
        }
    }

    public static synchronized void save(MinecraftServer server) {
        Properties p = new Properties();
        for (int i = 0; i < 3; i++) {
            Slot slot = SLOTS[i];
            if (slot.floor == null || slot.dimension == null) continue;
            String prefix = "slot." + (i + 1) + ".";
            p.setProperty(prefix + "dimension", slot.dimension);
            p.setProperty(prefix + "floor", slot.floor.getX() + "," + slot.floor.getY() + "," + slot.floor.getZ());
            if (slot.textSet && slot.textDimension != null) {
                p.setProperty(prefix + "textDimension", slot.textDimension);
                p.setProperty(prefix + "textX", Double.toString(slot.textX));
                p.setProperty(prefix + "textY", Double.toString(slot.textY));
                p.setProperty(prefix + "textZ", Double.toString(slot.textZ));
            }
            if (RESULT_IDS[i] != null) p.setProperty("result." + (i + 1), RESULT_IDS[i].toString());
        }
        Path file = file(server);
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) { p.store(out, "BlockParty Podium2 locations"); }
        } catch (Exception ex) { BlockPartyMod.LOGGER.error("Could not save Podium2 configuration.", ex); }
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE_NAME);
    }

    public static synchronized void setSlot(MinecraftServer server, ServerPlayer player, int number) {
        checkSlot(number);
        BlockPos feet = player.blockPosition();
        ServerLevel level = player.serverLevel();
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                || !level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)) {
            throw new IllegalArgumentException("Stå på et solid gulv med to frie blokker over deg.");
        }
        Slot slot = SLOTS[number - 1];
        slot.dimension = level.dimension().location().toString();
        slot.floor = feet.below().immutable();
        save(server);
        refreshSlot(level, number - 1);
    }

    /** Saves one shared anchor for the two fixed text lines of a podium slot. */
    public static synchronized void setTextPosition(MinecraftServer server, ServerPlayer player, int number) {
        checkSlot(number);
        Slot slot = SLOTS[number - 1];
        if (slot.dimension == null) throw new IllegalStateException("Sett podiumplassen med /bp podium set " + number + " før du plasserer teksten.");
        if (!slot.dimension.equals(player.serverLevel().dimension().location().toString()))
            throw new IllegalArgumentException("Teksten må plasseres i samme dimensjon som podiumplassen.");
        slot.textDimension = player.serverLevel().dimension().location().toString();
        slot.textX = player.getX();
        slot.textY = player.getY() + 2.0D;
        slot.textZ = player.getZ();
        slot.textSet = true;
        save(server);
        ServerLevel podiumLevel = findLevel(server, slot.dimension);
        if (podiumLevel != null) refreshSlot(podiumLevel, number - 1);
    }

    /** Removes only the two text displays for a slot and clears its saved text anchor. */
    public static synchronized void clearTextPosition(MinecraftServer server, int number) {
        checkSlot(number);
        Slot slot = SLOTS[number - 1];
        slot.textDimension = null;
        slot.textX = slot.textY = slot.textZ = 0.0D;
        slot.textSet = false;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getEntities().getAll()) {
                if (entity == null) continue;
                if (entity.getTags().contains(tag(number - 1, "name"))
                        || entity.getTags().contains(tag(number - 1, "place"))) {
                    entity.discard();
                }
            }
        }
        save(server);
    }

    public static synchronized void clearResults(MinecraftServer server) {
        // A new match clears only the previous players/NPCs. The placement labels
        // are fixed podium signage and must remain visible permanently.
        for (int i = 0; i < 3; i++) {
            RESULT_IDS[i] = null;
            removeSlotEntities(server, i, false);
            ServerLevel level = findLevel(server, SLOTS[i].dimension);
            if (level != null) refreshSlot(level, i);
        }
        save(server);
    }

    public static synchronized void publishResults(MinecraftServer server, List<UUID> placements) {
        for (int i = 0; i < 3; i++) {
            RESULT_IDS[i] = null;
            removeSlotEntities(server, i, false);
        }
        for (int i = 0; i < Math.min(3, placements.size()); i++) {
            UUID uuid = placements.get(i);
            if (PlayerStatsManager.getRecord(uuid).name().equals("Unknown")) continue;
            RESULT_IDS[i] = uuid;
        }
        // Refresh every configured slot, including slots without a player result,
        // so "Kom på X. plass" is always recreated and never depends on placement.
        for (int i = 0; i < 3; i++) {
            ServerLevel level = findLevel(server, SLOTS[i].dimension);
            if (level != null) refreshSlot(level, i);
        }
        save(server);
    }

    public static synchronized void paste(MinecraftServer server, int number) {
        checkSlot(number);
        Slot slot = SLOTS[number - 1];
        if (slot.floor == null || RESULT_IDS[number - 1] == null)
            throw new IllegalStateException("Det er ingen lagret plassering for denne podiumplassen ennå.");
        ServerLevel level = findLevel(server, slot.dimension);
        if (level == null) throw new IllegalStateException("Dimensjonen for podiumplassen er ikke lastet.");
        refreshSlot(level, number - 1);
    }

    private static ServerLevel findLevel(MinecraftServer server, String dimension) {
        if (dimension == null) return null;
        for (ServerLevel level : server.getAllLevels())
            if (level.dimension().location().toString().equals(dimension)) return level;
        return null;
    }

    private static void refreshSlot(ServerLevel level, int index) {
        removeSlotEntities(level, index);
        Slot slot = SLOTS[index];
        if (slot.floor == null || !level.dimension().location().toString().equals(slot.dimension)) return;
        UUID uuid = RESULT_IDS[index];
        PlayerStatsManager.PlayerRecord record = uuid == null ? null : PlayerStatsManager.getRecord(uuid);
        ChatFormatting placeColor = index == 0 ? ChatFormatting.GREEN : index == 1 ? ChatFormatting.YELLOW : ChatFormatting.GOLD;
        Component place = Component.literal("Kom på " + (index + 1) + ". plass").withStyle(placeColor);
        Component name = record == null ? null : Component.literal(record.name())
                .withStyle(PlayerStatsManager.getRankColor(PlayerStatsManager.getRank(record.points())));
        double x = slot.floor.getX() + 0.5, y = slot.floor.getY() + 2.25, z = slot.floor.getZ() + 0.5;
        double textX = slot.textSet && level.dimension().location().toString().equals(slot.textDimension) ? slot.textX : x;
        double textY = slot.textSet && level.dimension().location().toString().equals(slot.textDimension) ? slot.textY : y;
        double textZ = slot.textSet && level.dimension().location().toString().equals(slot.textDimension) ? slot.textZ : z;
        // Always show the placement line as a preview, even before a match has
        // produced a player result for this slot.
        if (name == null) {
            BlockPartyText.spawnTextDisplay(level, textX, textY - 0.16, textZ, 90.0F,
                    place, 0.75F, tag(index, "place"));
            return;
        }
        PodiumNpcEntity npc = PodiumNpcEntities.PODIUM_NPC.get().create(level);
        if (npc != null) {
            ServerPlayer representedPlayer = level.getServer().getPlayerList().getPlayer(uuid);
            GameProfile profile = representedPlayer != null
                    ? representedPlayer.getGameProfile()
                    : new GameProfile(uuid, record.name());
            npc.setPlayerProfile(profile);
            npc.moveTo(x, slot.floor.getY() + 1.0D, z, 90.0F, 0.0F);
            npc.setYBodyRot(90.0F);
            npc.setYHeadRot(90.0F);
            npc.addTag(tag(index, "npc"));
            npc.setNoAi(true);
            npc.setNoGravity(true);
            npc.setInvulnerable(true);
            npc.noPhysics = true;
            level.addFreshEntity(npc);
        }
        BlockPartyText.spawnTextDisplay(level, textX, textY + 0.16, textZ, 90.0F, name, 1.0F, tag(index, "name"));
        BlockPartyText.spawnTextDisplay(level, textX, textY - 0.16, textZ, 90.0F, place, 0.75F, tag(index, "place"));
    }

    private static void removeSlotEntities(MinecraftServer server, int index) {
        removeSlotEntities(server, index, true);
    }
    private static void removeSlotEntities(MinecraftServer server, int index, boolean includePlacementLabel) {
        for (ServerLevel level : server.getAllLevels()) {
            removeSlotEntities(level, index, includePlacementLabel);
        }
    }
    private static void removeSlotEntities(ServerLevel level, int index) {
        removeSlotEntities(level, index, true);
    }
    private static void removeSlotEntities(ServerLevel level, int index, boolean includePlacementLabel) {
        for (Entity entity : level.getEntities().getAll()) {
            if (entity == null) continue;
            if (entity.getTags().contains(tag(index, "npc"))
                    || entity.getTags().contains(tag(index, "name"))
                    || (includePlacementLabel && entity.getTags().contains(tag(index, "place")))) {
                entity.discard();
            }
        }
    }
    private static String tag(int index, String line) { return TAG_PREFIX + (index + 1) + "_" + line; }
    private static void checkSlot(int number) {
        if (number < 1 || number > 3) throw new IllegalArgumentException("Podiumplassen må være 1, 2 eller 3.");
    }
}
