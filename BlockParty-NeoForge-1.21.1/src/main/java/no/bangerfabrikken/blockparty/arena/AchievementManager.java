package no.bangerfabrikken.blockparty.arena;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class AchievementManager {
    public enum Category { COMPLETED, IN_PROGRESS, LOCKED }
    public record Achievement(String id, String title, String description, String stat, int target) {}
    public record Entry(Achievement achievement, int progress, long completedAt) {
        public boolean completed() { return completedAt > 0; }
    }

    private static final String FILE = "blockparty-achievements.properties";
    private static final Map<String, Achievement> CATALOGUE = new LinkedHashMap<>();
    private static final Map<UUID, Map<String, Integer>> PROGRESS = new HashMap<>();
    private static final Map<UUID, Map<String, Long>> COMPLETED = new HashMap<>();
    private static MinecraftServer server;

    static {
        add("first_match", "Første steg", "Spill din første match", "matches", 1);
        add("matches_10", "Fast inventar", "Spill 10 matcher", "matches", 10);
        add("matches_25", "Stammis", "Spill 25 matcher", "matches", 25);
        add("matches_50", "Veteran", "Spill 50 matcher", "matches", 50);
        add("matches_100", "BlockParty-fanatiker", "Spill 100 matcher", "matches", 100);
        add("matches_250", "En del av inventaret", "Spill 250 matcher", "matches", 250);
        add("win_1", "Første seier", "Vinn 1 match", "wins", 1);
        add("win_5", "Vinneren", "Vinn 5 matcher", "wins", 5);
        add("win_10", "På vinnersporet", "Vinn 10 matcher", "wins", 10);
        add("win_25", "Ustoppelig", "Vinn 25 matcher", "wins", 25);
        add("win_50", "BlockParty-legende", "Vinn 50 matcher", "wins", 50);
        add("win_100", "Hall of Fame", "Vinn 100 matcher", "wins", 100);
        add("loss_1", "Første nederlag", "Tap din første match", "losses", 1);
        add("loss_5", "Det gikk nesten", "Tap 5 matcher", "losses", 5);
        add("loss_10", "Bedre lykke neste gang", "Tap 10 matcher", "losses", 10);
        add("loss_25", "Du gir deg ikke", "Tap 25 matcher", "losses", 25);
        add("rounds_10", "Første steg på gulvet", "Overlev 10 runder totalt", "rounds", 10);
        add("rounds_50", "Fargeekspert", "Overlev 50 runder totalt", "rounds", 50);
        add("rounds_100", "Reflekser", "Overlev 100 runder totalt", "rounds", 100);
        add("rounds_500", "Gulvets mester", "Overlev 500 runder totalt", "rounds", 500);
        add("powerups_1", "Power-Up-jeger", "Samle ditt første Power-Up", "powerups", 1);
        add("powerups_10", "Power-Up-samler", "Samle 10 Power-Ups", "powerups", 10);
        add("powerups_50", "Power-Up-mester", "Samle 50 Power-Ups", "powerups", 50);
        add("powerups_100", "Fulladet", "Samle 100 Power-Ups", "powerups", 100);
        add("speed_1", "Raskere enn lyset", "Plukk opp SPEED UPGRADE", "powerup:SPEED_UPGRADE", 1);
        add("jump_1", "Høytflyvende", "Plukk opp SUPER JUMP", "powerup:SUPER_JUMP", 1);
        add("blackout_1", "Mørkredd?", "Plukk opp BLACKOUT", "powerup:BLACKOUT", 1);
        add("fake_color_1", "Ikke stol på øynene", "Plukk opp FAKE COLOR", "powerup:FAKE_COLOR", 1);
        add("panic_1", "Full panikk", "Plukk opp PANIC MODE", "powerup:PANIC_MODE", 1);
        add("tnt_1", "Eksplosiv start", "Plukk opp TNT", "powerup:TNT", 1);
        add("music_1", "DJ-en", "Stem på en sang", "music_votes", 1);
        add("music_10", "Musikksmak", "Stem på 10 sanger", "music_votes", 10);
        add("memory_1", "Husk dette", "Spill en Memory Mode-match", "mode:MEMORY", 1);
        add("hardcore_1", "Ingen nåde", "Spill en Hardcore Mode-match", "mode:HARDCORE", 1);
        add("blockparty_10", "BlockParty-danser", "Spill 10 BlockParty-matcher", "mode:BLOCKPARTY", 10);
        add("first_round_out", "Rett ut igjen", "Bli eliminert i første runde", "first_round_elims", 1);
        add("leap_1", "Hopp i det", "Bruk LEAP BOOST", "powerup:LEAP", 1);
    }

    private AchievementManager() {}
    private static void add(String id, String title, String description, String stat, int target) {
        CATALOGUE.put(id, new Achievement(id, title, description, stat, target));
    }

    public static synchronized void load(MinecraftServer minecraftServer) {
        server = minecraftServer;
        PROGRESS.clear(); COMPLETED.clear();
        Path file = file();
        if (!Files.exists(file)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
            for (String raw : p.getProperty("player.ids", "").split(",")) {
                if (raw.isBlank()) continue;
                UUID uuid = UUID.fromString(raw.trim());
                Map<String,Integer> values = new HashMap<>();
                Map<String,Long> dates = new HashMap<>();
                for (Achievement a : CATALOGUE.values()) {
                    String prefix = "player." + uuid + ".";
                    String legacyId = "blockparty_10".equals(a.id()) ? "classic_10" : a.id();
                    int value = parseInt(p.getProperty(prefix + "progress." + a.id(),
                            p.getProperty(prefix + "progress." + legacyId, "0")));
                    if (value > 0) values.merge(a.stat(), value, Math::max);
                    long completed = parseLong(p.getProperty(prefix + "completed." + a.id(),
                            p.getProperty(prefix + "completed." + legacyId, "0")));
                    if (completed > 0) dates.put(a.id(), completed);
                }
                PROGRESS.put(uuid, values); COMPLETED.put(uuid, dates);
            }
        } catch (Exception e) { BlockPartyMod.LOGGER.error("Could not load BlockParty achievements", e); }
    }

    private static int parseInt(String s) { try { return Math.max(0,Integer.parseInt(s)); } catch(Exception e){return 0;} }
    private static long parseLong(String s) { try { return Math.max(0,Long.parseLong(s)); } catch(Exception e){return 0;} }
    private static Path file() { return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE); }

    public static synchronized void save() {
        if (server == null) return;
        Properties p = new Properties();
        Set<UUID> ids = new LinkedHashSet<>(PROGRESS.keySet()); ids.addAll(COMPLETED.keySet());
        p.setProperty("player.ids", String.join(",", ids.stream().map(UUID::toString).toList()));
        for (UUID uuid : ids) {
            String prefix = "player." + uuid + ".";
            Map<String,Integer> values = PROGRESS.getOrDefault(uuid, Map.of());
            Map<String,Long> dates = COMPLETED.getOrDefault(uuid, Map.of());
            for (Achievement a : CATALOGUE.values()) {
                p.setProperty(prefix + "progress." + a.id(), Integer.toString(values.getOrDefault(a.stat(),0)));
                p.setProperty(prefix + "completed." + a.id(), Long.toString(dates.getOrDefault(a.id(),0L)));
            }
        }
        try { Files.createDirectories(file().getParent()); try(OutputStream out=Files.newOutputStream(file())) {
            p.store(out,"BlockParty permanent achievements");
        }} catch(IOException e){BlockPartyMod.LOGGER.error("Could not save BlockParty achievements",e);}
    }

    public static synchronized void record(ServerPlayer player, String stat, int amount) {
        if (player == null || amount <= 0 || stat == null) return;
        UUID uuid = player.getUUID();
        Map<String,Integer> values = PROGRESS.computeIfAbsent(uuid, k -> new HashMap<>());
        values.merge(stat, amount, Integer::sum);
        boolean unlocked = false;
        Map<String,Long> dates = COMPLETED.computeIfAbsent(uuid, k -> new HashMap<>());
        for (Achievement a : CATALOGUE.values()) {
            if (!a.stat().equals(stat) || dates.containsKey(a.id())) continue;
            if (values.getOrDefault(stat,0) >= a.target()) {
                dates.put(a.id(), System.currentTimeMillis());
                unlocked = true;
                awardVanillaAdvancement(player, a);
            }
        }
        save();
    }

    private static void awardVanillaAdvancement(ServerPlayer player, Achievement achievement) {
        net.minecraft.resources.ResourceLocation id =
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("blockparty", achievement.id());
        net.minecraft.advancements.AdvancementHolder holder =
                player.getServer().getAdvancements().get(id);
        if (holder == null) {
            BlockPartyMod.LOGGER.warn("Missing BlockParty advancement definition: {}", id);
            return;
        }
        // The advancement's impossible criterion is awarded by the server when
        // the corresponding persistent BlockParty achievement is completed.
        player.getAdvancements().award(holder, "unlock");
    }

    public static synchronized List<Entry> entries(ServerPlayer player, Category category) {
        UUID uuid=player.getUUID();
        Map<String,Integer> values=PROGRESS.getOrDefault(uuid,Map.of());
        Map<String,Long> dates=COMPLETED.getOrDefault(uuid,Map.of());
        List<Entry> result=new ArrayList<>();
        for(Achievement a:CATALOGUE.values()){
            int value=values.getOrDefault(a.stat(),0);
            long done=dates.getOrDefault(a.id(),0L);
            Category state=done>0?Category.COMPLETED:value>0?Category.IN_PROGRESS:Category.LOCKED;
            if(state==category) result.add(new Entry(a,Math.min(value,a.target()),done));
        }
        return result;
    }

    public static synchronized int count(ServerPlayer p, Category c) { return entries(p,c).size(); }
    public static synchronized String completedAt(long epoch) {
        return DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Oslo"))
                .format(Instant.ofEpochMilli(epoch));
    }
}
