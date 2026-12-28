package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvent;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.sound.ModSounds;

import java.io.InputStream;
import java.util.Properties;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The official, built-in BlockParty playlist. */
public final class MusicTrackManager {
    private static final Map<String, Track> TRACKS = new LinkedHashMap<>();
    private static final Map<String, Track> XMAS_TRACKS = new LinkedHashMap<>();

    private MusicTrackManager() { }

    public record Track(String id, String name, String artist, int bpm, double durationSeconds,
                        Holder<SoundEvent> sound, ResourceLocation soundId) {
        /** Audio playback is advanced in server ticks, each representing 1/20 second. */
        public int durationTicks() {
            return Math.max(1, (int) Math.round(durationSeconds * 20.0));
        }
    }

    /** Kept as a server lifecycle hook; the official playlist is intentionally fixed. */
    public static synchronized void load(MinecraftServer server) {
        TRACKS.clear();
        XMAS_TRACKS.clear();
        Properties durations = loadBundledDurations();
        add("bangerfabrikken", "BlockParty", "Bangerfabrikken", 128, duration(durations, "bangerfabrikken", 216.240),
                ModSounds.MUSIC_BANGERFABRIKKEN, "music_bangerfabrikken");
        add("odin_moon", "Odin er en alkis - Moon Edition", "Bangerfabrikken", 128, duration(durations, "odin_moon", 120.000),
                ModSounds.MUSIC_ODIN_MOON, "music_odin_moon");
        add("stille_anders", "Stille Anders [Indiepop]", "Bangerfabrikken", 0, duration(durations, "stille_anders", 211.960),
                ModSounds.MUSIC_STILLE_ANDERS, "music_stille_anders");
        add("hjulene_pa_bussen_olli", "Hjulene på bussen (til Olli)", "Bangerfabrikken", 0, duration(durations, "hjulene_pa_bussen_olli", 74.560),
                ModSounds.MUSIC_HJULENE_OLLI, "music_hjulene_pa_bussen_olli");
        add("odin_terrorist", "Odin er en terrorist", "Bangerfabrikken", 0, duration(durations, "odin_terrorist", 176.800),
                ModSounds.MUSIC_ODIN_TERRORIST, "music_odin_terrorist");
        add("exige_2014_launchpad_mix", "2014 Launchpad Mix", "Exige", 0, duration(durations, "exige_2014_launchpad_mix", 364.042449),
                ModSounds.MUSIC_EXIGE_2014_LAUNCHPAD_MIX, "music_exige_2014_launchpad_mix");
        add("hau_hau_hau", "Hau Hau Hau", "Bangerfabrikken", 0, duration(durations, "hau_hau_hau", 110.999979),
                ModSounds.MUSIC_HAU_HAU_HAU, "music_hau_hau_hau");
        add("fest_hos_toby", "Fest hos Toby", "Bangerfabrikken", 0, duration(durations, "fest_hos_toby", 145.840167),
                ModSounds.MUSIC_FEST_HOS_TOBY, "music_fest_hos_toby");
        add("konfliktpartiet", "Konfliktpartiet", "Bangerfabrikken", 0, duration(durations, "konfliktpartiet", 53.400),
                ModSounds.MUSIC_KONFLIKTPARTIET, "music_konfliktpartiet");
        add("hms_er_best", "HMS er best!", "Bangerfabrikken", 0, duration(durations, "hms_er_best", 119.797551),
                ModSounds.MUSIC_HMS_ER_BEST, "music_hms_er_best");
        add("stianorway_damer_objekter", "Damer, Objekter", "StianNorway", 64, duration(durations, "stianorway_damer_objekter", 75.680), ModSounds.MUSIC_STIANORWAY_DAMER_OBJEKTER, "music_stianorway_damer_objekter");
        add("stianorway_vi_maa_ikke_si_et_ord", "Vi må ikke si et ord", "StianNorway", 119, duration(durations, "stianorway_vi_maa_ikke_si_et_ord", 193.980), ModSounds.MUSIC_STIANORWAY_VI_MAA_IKKE_SI_ET_ORD, "music_stianorway_vi_maa_ikke_si_et_ord");
        add("luxus_leverpostei_plastisk_kirurgi", "Plastisk Kirurgi", "Luxus Leverpostei", 137, duration(durations, "luxus_leverpostei_plastisk_kirurgi", 241.429), ModSounds.MUSIC_LUXUS_PLASTISK_KIRURGI, "music_luxus_leverpostei_plastisk_kirurgi");
        add("kaptein_sabeltann_pinkys_sang", "Pinkys Sang", "Kaptein Sabeltann", 116, duration(durations, "kaptein_sabeltann_pinkys_sang", 158.699), ModSounds.MUSIC_KAPTEIN_SABELTANN_PINKYS_SANG, "music_kaptein_sabeltann_pinkys_sang");
        add("luxus_leverpostei_195", "§195", "Luxus Leverpostei", 140, duration(durations, "luxus_leverpostei_195", 196.011), ModSounds.MUSIC_LUXUS_195, "music_luxus_leverpostei_195");
        add("luxus_leverpostei_sur_mus", "Sur Mus", "Luxus Leverpostei", 79, duration(durations, "luxus_leverpostei_sur_mus", 210.049), ModSounds.MUSIC_LUXUS_SUR_MUS, "music_luxus_leverpostei_sur_mus");
        add("oingo_boingo_little_girls_pedobear", "Little Girls [PedoBear]", "Oingo Boingo", 173, duration(durations, "oingo_boingo_little_girls_pedobear", 136.928), ModSounds.MUSIC_OINGO_BOINGO_LITTLE_GIRLS_PEDOBEAR, "music_oingo_boingo_little_girls_pedobear");
        add("inni_hodet_ditt", "Inni Hodet Ditt", "BareTruls", 109, duration(durations, "inni_hodet_ditt", 220.891), ModSounds.MUSIC_INNI_HODET_DITT, "music_inni_hodet_ditt");
        add("odin_alkis_dubstep", "Odin er en alkis [Dubstep]", "Bangerfabrikken", 140, duration(durations, "odin_alkis_dubstep", 99.960), ModSounds.MUSIC_ODIN_ALKIS_DUBSTEP, "music_odin_alkis_dubstep");
        add("nena_99_luftballons", "99 Luftballons", "Nena", 97, duration(durations, "nena_99_luftballons", 228.574), ModSounds.MUSIC_NENA_99_LUFTBALLONS, "music_nena_99_luftballons");
        add("det_gar_likar_no", "Det Går Likar No", "D.D.E.", 129, duration(durations, "det_gar_likar_no", 195.214), ModSounds.MUSIC_DET_GAR_LIKAR_NO, "music_det_gar_likar_no");
        add("daseduft_i_luften", "Dåseduft i luften", "Kjell \"Kjellen\" Bigset", 78, duration(durations, "daseduft_i_luften", 169.454), ModSounds.MUSIC_DASEDUFT_I_LUFTEN, "music_daseduft_i_luften");
        add("pink_cloud", "Pink Cloud (feat. Max Collins)", "Pegboard Nerds", 82, duration(durations, "pink_cloud", 215.054), ModSounds.MUSIC_PINK_CLOUD, "music_pink_cloud");
        add("jahn_teigen_optimist", "Optimist", "Jahn Teigen", 117, duration(durations, "jahn_teigen_optimist", 180.0), ModSounds.MUSIC_JAHN_TEIGEN_OPTIMIST, "music_jahn_teigen_optimist");
        add("atom_bomb_baby", "Atom Bomb Baby", "The Five Stars", 162, duration(durations, "atom_bomb_baby", 180.0), ModSounds.MUSIC_ATOM_BOMB_BABY, "music_atom_bomb_baby");
        add("uranium_fever", "Uranium Fever", "Elton Britt", 120, duration(durations, "uranium_fever", 180.0), ModSounds.MUSIC_URANIUM_FEVER, "music_uranium_fever");
        add("bremsespor", "Bremsespor", "Bangerfabrikken", 94, duration(durations, "bremsespor", 180.0), ModSounds.MUSIC_BREMSESPOR, "music_bremsespor");
        add("liten_tiss", "Liten tiss", "Bangerfabrikken", 115, duration(durations, "liten_tiss", 180.0), ModSounds.MUSIC_LITEN_TISS, "music_liten_tiss");
        add("vengaboys_boom_boom_boom_boom", "Boom, Boom, Boom, Boom!!", "Vengaboys", 136, duration(durations, "vengaboys_boom_boom_boom_boom", 202.594), ModSounds.MUSIC_VENGABOYS_BOOM_BOOM_BOOM_BOOM, "music_vengaboys_boom_boom_boom_boom");
        add("vengaboys_we_like_to_party", "We Like to Party!", "Vengaboys", 136, duration(durations, "vengaboys_we_like_to_party", 222.459), ModSounds.MUSIC_VENGABOYS_WE_LIKE_TO_PARTY, "music_vengaboys_we_like_to_party");
        add("fattern_badekaret_til_pelle", "Badekaret til Pelle", "Fattern", 123, duration(durations, "fattern_badekaret_til_pelle", 148.894), ModSounds.MUSIC_FATTERN_BADEKARET_TIL_PELLE, "music_fattern_badekaret_til_pelle");
        add("calcutta", "Calcutta", "Dr. Bombay", 140, duration(durations, "calcutta", 180.0), ModSounds.MUSIC_CALCUTTA, "music_calcutta");
        addCustom("custom_1", 1, durations);
        addCustom("custom_2", 2, durations);
        addCustom("custom_3", 3, durations);
        addCustom("custom_4", 4, durations);
        addCustom("custom_5", 5, durations);
        addCustom("custom_6", 6, durations);
        addCustom("custom_7", 7, durations);
        addCustom("custom_8", 8, durations);
        for (int slot = 1; slot <= 8; slot++) {
            String customId = "custom_" + slot;
            ResourceLocation customSoundId = ResourceLocation.fromNamespaceAndPath(ModSounds.MUSIC_NAMESPACE, "music_" + customId);
            TRACKS.put(customId, new Track(customId, "Custom Track " + slot, "Bangerfabrikken", 0,
                    duration(durations, customId, 180.0), ModSounds.CUSTOM_MUSIC_SOUNDS.get(slot - 1), customSoundId));
        }
        addXmas("oslo_gospelkor_en_stjerne_skinner_i_natt", "En stjerne skinner i natt", "Oslo Gospelkor", duration(durations, "oslo_gospelkor_en_stjerne_skinner_i_natt", 180.0), ModSounds.MUSIC_XMAS_OSLO_GOSPELKOR_EN_STJERNE);
        addXmas("travellin_strawberries_the_stovel_dance", "The Støvel Dance", "Travellin' Strawberries", duration(durations, "travellin_strawberries_the_stovel_dance", 180.0), ModSounds.MUSIC_XMAS_TRAVELLIN_STRAWBERRIES_STOVEL_DANCE);
        addXmas("solvguttene_deilig_er_jorden", "Deilig er jorden", "Sølvguttene", duration(durations, "solvguttene_deilig_er_jorden", 180.0), ModSounds.MUSIC_XMAS_SOLVGUTTENE_DEILIG_ER_JORDEN);
        addXmas("andy_most_wonderful", "It's the Most Wonderful Time of the Year", "Andy Williams", duration(durations, "andy_most_wonderful", 180.0), ModSounds.MUSIC_XMAS_ANDY_MOST_WONDERFUL);
        addXmas("mariah_all_i_want", "All I Want For Christmas Is You", "Mariah Carey", duration(durations, "mariah_all_i_want", 180.0), ModSounds.MUSIC_XMAS_MARIAH_ALL_I_WANT);
        addXmas("prebz_nissen_skarpe", "Nissen Må Skjerpe Seg", "PrebzOgDennis ft. Vidar Villa", duration(durations, "prebz_nissen_skarpe", 180.0), ModSounds.MUSIC_XMAS_PREBZ_NISSEN);
        addXmas("prebz_la_det_sno", "La Det Snø", "PrebzOgDennis", duration(durations, "prebz_la_det_sno", 180.0), ModSounds.MUSIC_XMAS_PREBZ_LA_DET_SNO);
        addXmas("wham_last_christmas", "Last Christmas", "Wham!", duration(durations, "wham_last_christmas", 180.0), ModSounds.MUSIC_XMAS_WHAM_LAST_CHRISTMAS);
        addXmas("bobby_jingle_bell_rock", "Jingle Bell Rock", "Bobby Helms", duration(durations, "bobby_jingle_bell_rock", 180.0), ModSounds.MUSIC_XMAS_BOBBY_JINGLE_BELL);
        addXmas("travellin_spikk_a_bitte_little", "Spikk a Bitte Little", "Travellin' Strawberries", duration(durations, "travellin_spikk_a_bitte_little", 180.0), ModSounds.MUSIC_XMAS_TRAVELLIN_SPIKK);
        addXmas("per_asplin_spikke_sage_lime_banke", "Spikke Sage Lime Banke", "Per Asplin", duration(durations, "per_asplin_spikke_sage_lime_banke", 180.0), ModSounds.MUSIC_XMAS_PER_ASPLIN_SPIKKE);
        addXmas("odin_jul", "Odin er en alkis (jul)", "Bangerfabrikken", duration(durations, "odin_jul", 180.0), ModSounds.MUSIC_XMAS_ODIN_JUL);
        addXmas("svingensongen", "Svingensongen", "Jul i Svingen", duration(durations, "svingensongen", 180.0), ModSounds.MUSIC_XMAS_SVINGENSONGEN);
        addXmas("mamsen_og_lillegutt", "Mamsen og Lillegutt", "Jul i Blåfjell", duration(durations, "mamsen_og_lillegutt", 180.0), ModSounds.MUSIC_XMAS_MAMSEN_OG_LILLEGUTT);
        addXmas("den_lure_nissen", "Den lure nissen", "Jul i Svingen", duration(durations, "den_lure_nissen", 180.0), ModSounds.MUSIC_XMAS_DEN_LURE_NISSEN);
        addXmas("julekveldsvisa", "Julekveldsvisa", "D.D.E.", duration(durations, "julekveldsvisa", 180.0), ModSounds.MUSIC_XMAS_JULEKVELDSVISA);
        addXmas("rockin_around_the_christmas_tree", "Rockin' Around The Christmas Tree", "Brenda Lee", duration(durations, "rockin_around_the_christmas_tree", 180.0), ModSounds.MUSIC_XMAS_ROCKIN_AROUND_THE_CHRISTMAS_TREE);
        addXmas("varres_jul", "Vårres jul", "Hans Rotmo", duration(durations, "varres_jul", 180.0), ModSounds.MUSIC_XMAS_VARRES_JUL);
        addXmas("odin_alkis_dubstep", "Odin er en alkis [Dubstep]", "Bangerfabrikken", duration(durations, "odin_alkis_dubstep", 99.960), ModSounds.MUSIC_ODIN_ALKIS_DUBSTEP);
        addXmas("daseduft_i_luften", "Dåseduft i luften", "Kjell \"Kjellen\" Bigset", duration(durations, "daseduft_i_luften", 169.454), ModSounds.MUSIC_DASEDUFT_I_LUFTEN);
        BlockPartyMod.LOGGER.info("Loaded {} main and {} Xmas BlockParty music track(s).", TRACKS.size(), XMAS_TRACKS.size());
    }

    private static Properties loadBundledDurations() {
        Properties durations = new Properties();
        try (InputStream input = MusicTrackManager.class.getResourceAsStream(
                "/assets/blockparty/music_durations.properties")) {
            if (input == null) {
                BlockPartyMod.LOGGER.warn("Bundled music duration manifest is missing; using fallback durations.");
                return durations;
            }
            durations.load(input);
        } catch (Exception exception) {
            BlockPartyMod.LOGGER.error("Could not read bundled music durations; using fallback values.", exception);
        }
        return durations;
    }

    private static double duration(Properties durations, String id, double fallback) {
        String raw = durations.getProperty(id);
        if (raw == null) {
            BlockPartyMod.LOGGER.warn("No measured duration for BlockParty track '{}'; using fallback {}s.", id, fallback);
            return fallback;
        }
        try {
            double measured = Double.parseDouble(raw.trim());
            if (Double.isFinite(measured) && measured > 0.0 && measured <= 3600.0) return measured;
        } catch (NumberFormatException ignored) { }
        BlockPartyMod.LOGGER.warn("Invalid measured duration for BlockParty track '{}': {}; using fallback {}s.", id, raw, fallback);
        return fallback;
    }

    private static void add(String id, String name, String artist, int bpm, double durationSeconds,
                            Holder<SoundEvent> sound, String eventPath) {
        ResourceLocation soundId = ResourceLocation.fromNamespaceAndPath(ModSounds.MUSIC_NAMESPACE, eventPath);
        TRACKS.put(id, new Track(id, name, artist, bpm, durationSeconds, sound, soundId));
    }


    private static void addCustom(String id, int slot, Properties durations) {
        ResourceLocation soundId = ResourceLocation.fromNamespaceAndPath(ModSounds.MUSIC_NAMESPACE, "music_" + id);
        TRACKS.put(id, new Track(id, "Custom Track " + slot, "Bangerfabrikken", 0,
                duration(durations, id, 180.0), ModSounds.CUSTOM_MUSIC_SOUNDS.get(slot - 1), soundId));
    }

    private static void addXmas(String id, String name, String artist, double durationSeconds, Holder<SoundEvent> sound) {
        ResourceLocation soundId = ResourceLocation.fromNamespaceAndPath(ModSounds.MUSIC_NAMESPACE, "music_" + id);
        XMAS_TRACKS.put(id, new Track(id, name, artist, 0, durationSeconds, sound, soundId));
    }

    public static synchronized List<Track> getTracks(String arenaId) {
        return "xmas".equalsIgnoreCase(arenaId) ? List.copyOf(XMAS_TRACKS.values()) : getTracks();
    }

    public static synchronized Track get(String arenaId, String id) {
        return "xmas".equalsIgnoreCase(arenaId) ? XMAS_TRACKS.get(id) : get(id);
    }

    public static synchronized List<Track> getTracks() { return List.copyOf(TRACKS.values()); }
    public static synchronized Track get(String id) { return TRACKS.get(id); }
}
