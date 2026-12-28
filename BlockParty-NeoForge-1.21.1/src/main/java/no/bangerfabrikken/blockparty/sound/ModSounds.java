package no.bangerfabrikken.blockparty.sound;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import no.bangerfabrikken.blockparty.BlockPartyMod;

/** Sound events shipped inside the mod; no separate resource pack is required. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, BlockPartyMod.MOD_ID);

    /** Separate built-in event namespace; audio files remain packaged in this mod JAR. */
    public static final String MUSIC_NAMESPACE = "blockparty_music";
    public static final DeferredRegister<SoundEvent> MUSIC_SOUND_EVENTS =
            DeferredRegister.create(BuiltInRegistries.SOUND_EVENT, MUSIC_NAMESPACE);

    public static final DeferredHolder<SoundEvent, SoundEvent> ROUND_START = sound("round_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROUND_END = sound("round_end");
    public static final DeferredHolder<SoundEvent, SoundEvent> COLOR_REVEAL = sound("color_reveal");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELIMINATION = sound("elimination");
    public static final DeferredHolder<SoundEvent, SoundEvent> BEACON_SPAWN = sound("beacon_spawn");
    public static final DeferredHolder<SoundEvent, SoundEvent> POWERUP_PICKUP = sound("powerup_pickup");
    public static final DeferredHolder<SoundEvent, SoundEvent> VICTORY = sound("victory");
    public static final DeferredHolder<SoundEvent, SoundEvent> YAY = sound("yay");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_BANGERFABRIKKEN = musicSound("music_bangerfabrikken");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_ODIN_MOON = musicSound("music_odin_moon");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_STILLE_ANDERS = musicSound("music_stille_anders");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_HJULENE_OLLI = musicSound("music_hjulene_pa_bussen_olli");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_ODIN_TERRORIST = musicSound("music_odin_terrorist");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_EXIGE_2014_LAUNCHPAD_MIX = musicSound("music_exige_2014_launchpad_mix");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_HAU_HAU_HAU = musicSound("music_hau_hau_hau");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_FEST_HOS_TOBY = musicSound("music_fest_hos_toby");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_KONFLIKTPARTIET = musicSound("music_konfliktpartiet");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_HMS_ER_BEST = musicSound("music_hms_er_best");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_STIANORWAY_DAMER_OBJEKTER = musicSound("music_stianorway_damer_objekter");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_STIANORWAY_VI_MAA_IKKE_SI_ET_ORD = musicSound("music_stianorway_vi_maa_ikke_si_et_ord");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_LUXUS_PLASTISK_KIRURGI = musicSound("music_luxus_leverpostei_plastisk_kirurgi");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_KAPTEIN_SABELTANN_PINKYS_SANG = musicSound("music_kaptein_sabeltann_pinkys_sang");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_LUXUS_195 = musicSound("music_luxus_leverpostei_195");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_LUXUS_SUR_MUS = musicSound("music_luxus_leverpostei_sur_mus");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_OINGO_BOINGO_LITTLE_GIRLS_PEDOBEAR = musicSound("music_oingo_boingo_little_girls_pedobear");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_INNI_HODET_DITT = musicSound("music_inni_hodet_ditt");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_ODIN_ALKIS_DUBSTEP = musicSound("music_odin_alkis_dubstep");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_NENA_99_LUFTBALLONS = musicSound("music_nena_99_luftballons");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DET_GAR_LIKAR_NO = musicSound("music_det_gar_likar_no");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_DASEDUFT_I_LUFTEN = musicSound("music_daseduft_i_luften");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_PINK_CLOUD = musicSound("music_pink_cloud");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_JAHN_TEIGEN_OPTIMIST = musicSound("music_jahn_teigen_optimist");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_ATOM_BOMB_BABY = musicSound("music_atom_bomb_baby");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_URANIUM_FEVER = musicSound("music_uranium_fever");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_BREMSESPOR = musicSound("music_bremsespor");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_LITEN_TISS = musicSound("music_liten_tiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_VENGABOYS_BOOM_BOOM_BOOM_BOOM = musicSound("music_vengaboys_boom_boom_boom_boom");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_VENGABOYS_WE_LIKE_TO_PARTY = musicSound("music_vengaboys_we_like_to_party");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_FATTERN_BADEKARET_TIL_PELLE = musicSound("music_fattern_badekaret_til_pelle");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CALCUTTA = musicSound("music_calcutta");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_OSLO_GOSPELKOR_EN_STJERNE = musicSound("music_oslo_gospelkor_en_stjerne_skinner_i_natt");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_TRAVELLIN_STRAWBERRIES_STOVEL_DANCE = musicSound("music_travellin_strawberries_the_stovel_dance");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_SOLVGUTTENE_DEILIG_ER_JORDEN = musicSound("music_solvguttene_deilig_er_jorden");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_AMBIENT = musicSound("ambient_christmas");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_ANDY_MOST_WONDERFUL = musicSound("music_andy_most_wonderful");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_MARIAH_ALL_I_WANT = musicSound("music_mariah_all_i_want");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_PREBZ_NISSEN = musicSound("music_prebz_nissen_skarpe");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_PREBZ_LA_DET_SNO = musicSound("music_prebz_la_det_sno");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_WHAM_LAST_CHRISTMAS = musicSound("music_wham_last_christmas");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_BOBBY_JINGLE_BELL = musicSound("music_bobby_jingle_bell_rock");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_TRAVELLIN_SPIKK = musicSound("music_travellin_spikk_a_bitte_little");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_PER_ASPLIN_SPIKKE = musicSound("music_per_asplin_spikke_sage_lime_banke");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_ODIN_JUL = musicSound("music_odin_jul");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_SVINGENSONGEN = musicSound("music_svingensongen");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_MAMSEN_OG_LILLEGUTT = musicSound("music_mamsen_og_lillegutt");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_DEN_LURE_NISSEN = musicSound("music_den_lure_nissen");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_JULEKVELDSVISA = musicSound("music_julekveldsvisa");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_ROCKIN_AROUND_THE_CHRISTMAS_TREE = musicSound("music_rockin_around_the_christmas_tree");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_XMAS_VARRES_JUL = musicSound("music_varres_jul");

    /** Eight pre-registered extension slots. Add tracks through music_playlist.json without touching Java. */
    public static final java.util.List<DeferredHolder<SoundEvent, SoundEvent>> CUSTOM_MUSIC_SOUNDS =
            java.util.stream.IntStream.rangeClosed(1, 8)
                    .mapToObj(index -> musicSound("music_custom_" + index))
                    .toList();

    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_1 = musicSound("music_custom_1");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_2 = musicSound("music_custom_2");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_3 = musicSound("music_custom_3");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_4 = musicSound("music_custom_4");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_5 = musicSound("music_custom_5");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_6 = musicSound("music_custom_6");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_7 = musicSound("music_custom_7");
    public static final DeferredHolder<SoundEvent, SoundEvent> MUSIC_CUSTOM_8 = musicSound("music_custom_8");

    private ModSounds() { }

    private static DeferredHolder<SoundEvent, SoundEvent> musicSound(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MUSIC_NAMESPACE, name);
        return MUSIC_SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BlockPartyMod.MOD_ID, name);
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus modEventBus) {
        SOUND_EVENTS.register(modEventBus);
        MUSIC_SOUND_EVENTS.register(modEventBus);
    }
}
