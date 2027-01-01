package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Optional StageBox bridge. Reflection keeps StageBox optional at runtime.
 * BlockParty owns the show timing and colour; StageBox audio/speaker sync is never used.
 */
final class StageBoxController {
    private static final String LIGHT = "com.example.stagebox.block.entity.StageLightBlockEntity";
    private static final String SPOTLIGHT = "com.example.stagebox.block.entity.TrackingSpotlightBlockEntity";
    private static final String SETTINGS = "com.example.stagebox.spotlight.TrackingSpotlightSettings";
    private record SectionLook(int[] palette, int brightness, int pulse, int speed,
                               int effectMode, boolean wideSpread, int beamSize, int fountainMode) { }

    private static SectionLook sectionLook(String type) {
        return switch (type) {
            case "INTRO_TREKKSPILL" -> new SectionLook(
                    new int[]{0xFFD166, 0xFFF1C1, 0xD97706, 0xFFF7E6}, 25, 12, 7, 0, false, 10, 0);
            case "INTRO_FULL" -> new SectionLook(
                    new int[]{0xFFD166, 0x35C9FF, 0xFFF1C1, 0x8B5CF6}, 38, 20, 13, 2, true, 17, 2);
            case "VERSE_1", "VERSE_2", "VERSE_3", "VERSE_4", "VERSE_5" -> new SectionLook(
                    new int[]{0x22D3EE, 0x2563EB, 0x14B8A6, 0xA3E635}, 36, 22, 12, 0, false, 17, 1);
            case "PRE_CHORUS_1", "PRE_CHORUS_2", "PRE_CHORUS_3" -> new SectionLook(
                    new int[]{0x8B5CF6, 0xEC4899, 0x6366F1, 0xF0ABFC}, 50, 25, 18, 2, false, 19, 5);
            case "CHORUS_1", "CHORUS_2", "CHORUS_3", "CHORUS_4" -> new SectionLook(
                    new int[]{0xFF496C, 0xFFC857, 0x36C5D8, 0xA78BFA, 0xF4A6C1, 0xF7F3E8}, 86, 42, 34, 1, true, 19, 6);
            case "PRE_VERSE" -> new SectionLook(
                    new int[]{0x2563EB, 0x0F172A, 0x38BDF8, 0x1D4ED8}, 29, 14, 9, 0, false, 12, 0);
            case "INTERLUDE" -> new SectionLook(
                    new int[]{0x06B6D4, 0x7C3AED, 0x0EA5E9, 0xC4B5FD}, 34, 18, 10, 2, true, 19, 3);
            case "SOLO" -> new SectionLook(
                    new int[]{0xF97316, 0xFDE047, 0xEC4899, 0xFFFFFF}, 60, 28, 24, 1, false, 23, 6);
            case "OUTRO" -> new SectionLook(
                    new int[]{0xFFD166, 0xF97316, 0xFFF1C1, 0x7C2D12}, 42, 16, 9, 0, false, 15, 1);
            default -> null;
        };
    }

    private static final int[] CONCERT_PALETTE = {
            0x35C9FF, 0x8B5CF6, 0xEC4899, 0xFFD166, 0x22C55E, 0xF97316
    };

    private static boolean warnedMissing;
    private static boolean warnedLights;
    private static boolean warnedSpotlights;
    private static final Map<String, Integer> LAST_BRIGHTNESS = new HashMap<>();
    private static final Map<String, Integer> LAST_COLOR = new HashMap<>();
    private static final Map<String, String> LAST_SPOTLIGHT_STATE = new HashMap<>();

    private StageBoxController() { }

    static void tick(ServerLevel level, BlockPos floorA, BlockPos floorB,
                     BlockPos regionA, BlockPos regionB, String phase, String trackId,
                     double bpm, double beatOffsetTicks, int preMatchCountdownElapsedTicks,
                     UUID winnerId, ServerPlayer winner, long gameTick) {
        if (level == null || floorA == null || floorB == null) return;
        int minX = Math.min(floorA.getX(), floorB.getX()) - 12;
        int maxX = Math.max(floorA.getX(), floorB.getX()) + 12;
        int minZ = Math.min(floorA.getZ(), floorB.getZ()) - 12;
        int maxZ = Math.max(floorA.getZ(), floorB.getZ()) + 12;
        int minY = Math.min(floorA.getY(), floorB.getY()) - 10;
        int maxY = Math.max(floorA.getY(), floorB.getY()) + 40;
        if (regionA != null && regionB != null) {
            minX = Math.min(regionA.getX(), regionB.getX());
            maxX = Math.max(regionA.getX(), regionB.getX());
            minY = Math.min(regionA.getY(), regionB.getY()) - 2;
            maxY = Math.max(regionA.getY(), regionB.getY()) + 40;
            minZ = Math.min(regionA.getZ(), regionB.getZ());
            maxZ = Math.max(regionA.getZ(), regionB.getZ());
        }

        // Ordinary Stage Lights are the primary show and have their own isolated failure boundary.
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> lightClass = Class.forName(LIGHT, false, loader);
            List<?> lights = (List<?>) lightClass.getMethod("getLoadedLights",
                    net.minecraft.world.level.Level.class).invoke(null, level);

            // Match-end is a hard blackout. Only live gameplay and the dedicated
            // five-second pre-match cue may energize ordinary Stage Lights.
            boolean playablePhase = "PREPARE".equals(phase) || "SPLEEF".equals(phase)
                    || "MEMORY_REVEAL".equals(phase) || "MEMORY_FIND".equals(phase);
            boolean preMatchSequence = preMatchCountdownElapsedTicks >= 0
                    && preMatchCountdownElapsedTicks < 100;
            boolean showActive = playablePhase || preMatchSequence;
            int musicEnergy = MusicShowDirector.energy(trackId, gameTick);
            String sectionType = MusicShowDirector.sectionType(trackId, gameTick);
            SectionLook showLook = sectionLook(sectionType);
            int songStyle = MusicShowDirector.style(trackId);
            int[][] songPalettes = {
                    {0x22D3EE,0x2563EB,0xA78BFA,0xF0ABFC},
                    {0xF97316,0xFACC15,0xEF4444,0xFB7185},
                    {0x34D399,0x14B8A6,0x60A5FA,0xA3E635},
                    {0xE879F9,0xA855F7,0x6366F1,0xF472B6},
                    {0xFDE047,0xFB923C,0xF43F5E,0xF8FAFC},
                    {0x38BDF8,0x818CF8,0xC084FC,0xF0FDFA}
            };
            int[] songPalette = showLook != null ? showLook.palette() : songPalettes[songStyle];
            int managedLights = 0;
            for (Object light : lights) {
                BlockPos pos = (BlockPos) light.getClass().getMethod("getBlockPos").invoke(light);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                managedLights++;
                String key = level.dimension().location() + ":" + pos.asLong();
                int seed = Math.floorMod(pos.hashCode(), 10_000);

                // Keep roughly 60% of fixtures active at once; rotate the inactive group
                // every eight beats so the stage has breathing room without going dark.
                double gateBeatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
                double gateElapsedTicks = Math.max(0.0, gameTick - beatOffsetTicks);
                long gateCycle = (long) Math.floor(gateElapsedTicks / (gateBeatTicks * 8.0));
                boolean fixtureShowActive = preMatchSequence || (showActive
                        && (musicEnergy >= 72 || Math.floorMod(seed + (int) gateCycle, 5) < 3));

                // Never allow StageBox's own speaker/audio synchronization to drive BlockParty lights.
                invoke(light, "setSyncWithSpeaker",
                        new Class<?>[]{boolean.class, BlockPos.class, boolean.class}, false, pos, true);

                int lightingCue = showActive && !preMatchSequence
                        ? MusicShowDirector.lightingCueState(trackId, gameTick) : 0;
                if (lightingCue == 2) {
                    invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class}, 0, pos);
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, false, pos);
                    LAST_BRIGHTNESS.put(key, 0);
                    continue;
                }
                if (lightingCue == 1) {
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, true, pos);
                    invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class}, 100, pos);
                    invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, 0xFFFFFF, pos);
                    invoke(light, "setEffectMode", new Class<?>[]{int.class, BlockPos.class}, 0, pos);
                    LAST_BRIGHTNESS.put(key, 100);
                    LAST_COLOR.put(key, 0xFFFFFF);
                    continue;
                }

                if (!fixtureShowActive) {
                    int old = LAST_BRIGHTNESS.getOrDefault(key, 0);
                    int next = Math.max(0, old - 55); // fast blackout, normally within one controller update
                    if (next > 0) invoke(light, "setBrightnessPercent",
                            new Class<?>[]{int.class, BlockPos.class}, next, pos);
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class},
                            next > 0, pos);
                    LAST_BRIGHTNESS.put(key, next);
                    continue;
                }

                invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, true, pos);

                // The pre-match cue is deliberately independent of music timing:
                // a straight, narrow floor sweep for three seconds, then a rising
                // fan/beam lift for the final two seconds.
                if (preMatchSequence) {
                    boolean liftToSky = preMatchCountdownElapsedTicks >= 60;
                    int cueColor = liftToSky ? 0xB56CFF : 0x35C9FF;
                    int previousColor = LAST_COLOR.getOrDefault(key, cueColor);
                    int cueBlend = blendColor(previousColor, cueColor, 0.48);
                    LAST_COLOR.put(key, cueBlend);
                    LAST_BRIGHTNESS.put(key, liftToSky ? 72 : 64);
                    invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class},
                            liftToSky ? 72 : 64, pos);
                    invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, cueBlend, pos);
                    invoke(light, "setEffectMode", new Class<?>[]{int.class, BlockPos.class},
                            liftToSky ? 2 : 0, pos);
                    invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class},
                            liftToSky ? 14 : 18, pos);
                    invoke(light, "setDiscoWideSpread", new Class<?>[]{boolean.class, BlockPos.class},
                            liftToSky, pos);
                    invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class},
                            liftToSky ? 24 : 12, pos);
                    invoke(light, "setBeamRangeBlocks", new Class<?>[]{int.class, BlockPos.class},
                            192, pos);
                    continue;
                }

                // Stable position-derived offsets give every fixture its own movement and pulse timing.
                double beatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
                // Beat zero is the first measured musical transient, not necessarily
                // the first audio sample. Fractional BPM timing remains unrounded.
                double elapsedBeatTicks = gameTick - beatOffsetTicks;
                double beatPosition = elapsedBeatTicks / beatTicks;
                long beatIndex = (long) Math.floor(beatPosition);
                double beatFraction = beatPosition - beatIndex;
                int rhythmGroup = Math.floorMod(seed, 4);
                double pulsePhase = rhythmGroup == 3 ? (beatFraction - 0.5) * Math.PI * 2.0
                        : beatFraction * Math.PI * 2.0;
                double beatPulse = gameTick < beatOffsetTicks ? 0.0
                        : Math.pow(Math.max(0.0, Math.cos(pulsePhase)), 5.0);
                if (rhythmGroup == 1 && Math.floorMod(beatIndex, 2) != 0) beatPulse = 0.0;
                if (rhythmGroup == 2 && Math.floorMod(beatIndex, 4) != 0) beatPulse = 0.0;

                double slowCycle = gameTick / (150.0 + (seed % 45));
                double breath = 0.5 + 0.5 * Math.sin(slowCycle + (seed % 1000) / 1000.0 * Math.PI * 2.0);
                int energyLift = musicEnergy < 25 ? -7 : musicEnergy < 50 ? 0 : musicEnergy < 72 ? 8 : 16;
                int baseBrightness = showLook != null ? showLook.brightness() : 22 + energyLift;
                int pulseStrength = showLook != null ? showLook.pulse() : (musicEnergy >= 72 ? 55 : 36);
                int brightness = (int) Math.round(baseBrightness + breath * 8 + beatPulse * pulseStrength);
                brightness = Math.max(18, Math.min(92, brightness));

                int previousBrightness = LAST_BRIGHTNESS.getOrDefault(key, 0);
                int smoothedBrightness = previousBrightness + Math.max(-55, Math.min(35, brightness - previousBrightness));
                LAST_BRIGHTNESS.put(key, smoothedBrightness);
                invoke(light, "setBrightnessPercent",
                        new Class<?>[]{int.class, BlockPos.class}, smoothedBrightness, pos);

                // Use a restrained concert palette instead of unrestricted random hues.
                // Every four beats the palette advances; fixture offsets keep the stage varied.
                long colorCycle = Math.max(0L, beatIndex) / (musicEnergy >= 72 ? 2L : 4L);
                int paletteIndex = Math.floorMod((int) (colorCycle + seed / 3), songPalette.length);
                // Keep the full concert palette during the winner presentation too.
                // Only the dedicated winner-tracking spotlight uses the gold accent.
                int animatedColor = songPalette[paletteIndex];
                int previousColor = LAST_COLOR.getOrDefault(key, animatedColor);
                int blendedColor = blendColor(previousColor, animatedColor, 0.72);
                LAST_COLOR.put(key, blendedColor);
                invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, blendedColor, pos);

                // Each timecoded word in Dåseduft gets its own brief lighting hit.
                if (MusicShowDirector.isAccent(trackId, gameTick)) {
                    invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class}, 100, pos);
                    invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, 0xFFF4D6, pos);
                    invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class}, 24, pos);
                }

                // StageBox's native Rotate / Sparkle / Orbit modes are distributed by
                // fixture and changed on four-bar phrases to create concert-style sections.
                // Keep each fixture's movement pattern stable for the whole musical section.
                // Reassigning StageBox modes on beat/bar counters can snap a lamp to a new target.
                // A tiny slow speed wave adds life while its native movement remains continuous.
                boolean chorusLook = sectionType.startsWith("CHORUS");
                // Spread the native movement modes across chorus fixtures so the whole rig
                // does not repeat one identical movement at the same time.
                int effectMode = chorusLook ? Math.floorMod(seed / 7 + songStyle, 3)
                        : (showLook != null ? showLook.effectMode()
                        : (musicEnergy < 25 ? 0 : Math.floorMod(seed + songStyle, 3)));
                int baseSpeed = (showLook != null ? showLook.speed()
                        : (musicEnergy >= 72 ? 18 : musicEnergy < 25 ? 6 : 11))
                        + Math.floorMod(seed * 3 + songStyle * 5, showLook != null ? 7 : 12);
                int speed = Math.max(5, Math.min(75, baseSpeed
                        + (int) Math.round(Math.sin(gameTick / 70.0 + seed * 0.013) * 2.0)));
                invoke(light, "setEffectMode", new Class<?>[]{int.class, BlockPos.class}, effectMode, pos);
                invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class}, speed, pos);
                boolean wideSpread = chorusLook
                        ? Math.floorMod(seed / 5 + songStyle, 3) != 0
                        : (showLook != null
                        ? (showLook.wideSpread() && Math.floorMod(seed, 4) == 0)
                        : Math.floorMod(seed + songStyle, 3) == 0);
                invoke(light, "setDiscoWideSpread", new Class<?>[]{boolean.class, BlockPos.class},
                        wideSpread, pos);
                invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class},
                        (showLook != null ? showLook.beamSize() : 14 + (seed % 4) * 2), pos);
                // StageBox supports 32–256 blocks. Use a genuinely long throw so
                // beams can reach the dancefloor from high-mounted fixtures.
                invoke(light, "setBeamRangeBlocks", new Class<?>[]{int.class, BlockPos.class},
                        128 + (seed % 4) * 16, pos);
            }
            warnedMissing = false;
            warnedLights = false;
        } catch (ClassNotFoundException missing) {
            if (!warnedMissing) {
                BlockPartyMod.LOGGER.info("StageBox not detected; BlockParty stage lighting remains disabled.");
                warnedMissing = true;
            }
        } catch (Throwable error) {
            if (!warnedLights) {
                BlockPartyMod.LOGGER.warn("StageBox stage-light control failed; BlockParty will continue.", error);
                warnedLights = true;
            }
        }

        // Spark Fountains are optional and independently isolated: a missing class,
        // unsupported settings API or fountain failure cannot interrupt ordinary lights.
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> fountainClass = Class.forName("com.example.stagebox.block.entity.SparkFountainBlockEntity", false, loader);
            Class<?> settingsClass = Class.forName("com.example.stagebox.spark.SparkFountainSettings", false, loader);
            List<?> fountains = (List<?>) fountainClass.getMethod("getLoadedFountains",
                    net.minecraft.world.level.Level.class).invoke(null, level);
            Constructor<?> fountainCtor = settingsClass.getConstructor(boolean.class, boolean.class,
                    int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class);
            int managedFountains = 0;
            boolean showActive = ("PREPARE".equals(phase) || "SPLEEF".equals(phase)
                    || "MEMORY_REVEAL".equals(phase) || "MEMORY_FIND".equals(phase))
                    && preMatchCountdownElapsedTicks < 0;
            double fountainBeatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
            double fountainElapsed = Math.max(0.0, gameTick - beatOffsetTicks);
            long fountainBeat = (long) Math.floor(fountainElapsed / fountainBeatTicks);
            long fountainBar = fountainBeat / 4L;
            for (Object fountain : fountains) {
                BlockPos pos = (BlockPos) fountain.getClass().getMethod("getBlockPos").invoke(fountain);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                managedFountains++;
                String key = level.dimension().location() + ":fountain:" + pos.asLong();
                boolean enabled = showActive;
                int musicEnergy = MusicShowDirector.energy(trackId, gameTick);
                String sectionType = MusicShowDirector.sectionType(trackId, gameTick);
                SectionLook showLook = sectionLook(sectionType);
                int style = MusicShowDirector.style(trackId);
                int[] fountainPalette = showLook != null ? showLook.palette()
                        : new int[]{0x22D3EE,0xF97316,0x34D399,0xE879F9,0xFDE047,0x38BDF8};
                int fountainColor = nearestFountainColor(loader, fountainPalette[Math.floorMod(
                        (int) (fountainBar + pos.asLong()), fountainPalette.length)]);
                int seed = Math.floorMod(pos.hashCode(), 10_000);
                // Hand-authored song sections choose distinct fountain patterns as well as intensity.
                int mode = showLook != null ? Math.floorMod(showLook.fountainMode() + seed, 10)
                        : Math.floorMod((int) (fountainBar / 4L + seed), 10);
                int intensity = enabled ? (showLook != null ? showLook.brightness()
                        : (musicEnergy >= 72 ? 88 : musicEnergy >= 45 ? 62 : 36)) : 0;
                Object settings = fountainCtor.newInstance(enabled, false, mode,
                        5 + seed % 3, 55 + seed % 16, intensity,
                        48 + seed % 18, 36, 35 + seed % 31,
                        30 + seed % 31, fountainColor);
                String signature = settings.toString();
                if (!signature.equals(LAST_FOUNTAIN_STATE.get(key))) {
                    invoke(fountain, "applySettings",
                            new Class<?>[]{settingsClass, BlockPos.class, boolean.class}, settings, pos, true);
                    LAST_FOUNTAIN_STATE.put(key, signature);
                }
            }

        } catch (ClassNotFoundException missingFountain) {
            if (!warnedMissing) {
                BlockPartyMod.LOGGER.info("StageBox Spark Fountains not detected; ordinary Stage Lights remain available.");
                warnedMissing = true;
            }
        } catch (Throwable fountainError) {
            BlockPartyMod.LOGGER.warn("StageBox Spark Fountain control failed; ordinary Stage Lights remain active.", fountainError);
        }


        // Tracking Spotlights provide the directional five-second pre-match cue.
        // Their fixed pan points down the centre line of the dancefloor, then their
        // tilt rises smoothly toward the sky. Outside that cue they are hard-disabled,
        // including throughout FINISHING and the lobby.
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> spotlightClass = Class.forName(SPOTLIGHT, false, loader);
            List<?> spotlights = (List<?>) spotlightClass.getMethod("getLoadedSpotlights",
                    net.minecraft.world.level.Level.class).invoke(null, level);
            Class<?> settingsClass = Class.forName(SETTINGS, false, loader);
            Constructor<?> ctor = settingsClass.getConstructor(boolean.class, boolean.class, int.class,
                    UUID.class, String.class, int.class, int.class, int.class, int.class,
                    int.class, int.class, int.class, int.class);
            boolean cueActive = preMatchCountdownElapsedTicks >= 0
                    && preMatchCountdownElapsedTicks < 100;
            boolean liveShow = "PREPARE".equals(phase) || "SPLEEF".equals(phase)
                    || "MEMORY_REVEAL".equals(phase) || "MEMORY_FIND".equals(phase);
            double movementBeatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
            double movementBeatPosition = Math.max(0.0, gameTick - beatOffsetTicks) / movementBeatTicks;
            int centerX = (floorA.getX() + floorB.getX()) / 2;
            int centerZ = (floorA.getZ() + floorB.getZ()) / 2;
            int floorY = Math.min(floorA.getY(), floorB.getY());
            for (Object spotlight : spotlights) {
                BlockPos pos = (BlockPos) spotlight.getClass().getMethod("getBlockPos").invoke(spotlight);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                Object old = spotlight.getClass().getMethod("getSettings").invoke(spotlight);
                int trackingRange = (int) old.getClass().getMethod("trackingRangeBlocks").invoke(old);
                int beamSize = (int) old.getClass().getMethod("beamSizePercent").invoke(old);
                int beamRange = (int) old.getClass().getMethod("beamRangeBlocks").invoke(old);
                int homePan = (int) old.getClass().getMethod("homePanDegrees").invoke(old);
                int homeTilt = (int) old.getClass().getMethod("homeTiltDegrees").invoke(old);
                // Laser fixtures mounted on the lower truss (Y 234) point upward;
                // the upper truss (Y 252) keeps aiming down toward the dancefloor.
                boolean lowerSkyLaser = pos.getY() <= 243;
                if (cueActive || liveShow) {
                    double dx = centerX + 0.5 - (pos.getX() + 0.5);
                    double dz = centerZ + 0.5 - (pos.getZ() + 0.5);
                    int pan = (int) Math.round(Math.toDegrees(Math.atan2(dx, dz)));
                    double horizontalDistance = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
                    double downAngle = Math.toDegrees(Math.atan2(pos.getY() - floorY, horizontalDistance));
                    int cueBrightness;
                    int cueColor;
                    int liveBeamSize;
                    int tilt;
                    if (cueActive) {
                        int elapsed = preMatchCountdownElapsedTicks;
                        double liftProgress = Math.max(0.0, Math.min(1.0, (elapsed - 60) / 39.0));
                        tilt = lowerSkyLaser ? (int) Math.round(downAngle)
                                : (int) Math.round(downAngle + (-82.0 - downAngle) * liftProgress);
                        cueColor = elapsed < 60 ? 0x35C9FF : 0xB56CFF;
                        cueBrightness = elapsed < 60 ? 72 : 86;
                        liveBeamSize = Math.max(beamSize, 30);
                    } else {
                        int seed = Math.floorMod(pos.hashCode(), 997);
                        double phaseOffset = seed / 997.0 * Math.PI * 2.0;
                        double beatWave = Math.sin(movementBeatPosition * Math.PI / 2.0 + phaseOffset);
                        double phraseWave = Math.sin(movementBeatPosition * Math.PI / 8.0 + phaseOffset * 0.63);
                        int energy = MusicShowDirector.energy(trackId, gameTick);
                        String section = MusicShowDirector.sectionType(trackId, gameTick);
                        boolean chorusSection = section.startsWith("CHORUS");
                        // Chorus choreography deliberately uses large, distinct paths per fixture.
                        // Each lamp gets a different sweep / diagonal / orbit / figure-eight pattern,
                        // so the rig does not aim forward together or merely bob vertically.
                        if (chorusSection) {
                            int movementPattern = Math.floorMod(seed / 11, 4);
                            double t = movementBeatPosition * Math.PI / 2.0;
                            double panMotion;
                            double tiltMotion;
                            switch (movementPattern) {
                                case 0 -> {
                                    panMotion = Math.sin(t + phaseOffset) * 64.0;
                                    tiltMotion = Math.cos(t * 0.5 + phaseOffset) * 22.0;
                                }
                                case 1 -> {
                                    panMotion = Math.sin(t + phaseOffset) * 48.0
                                            + Math.sin(t * 0.5 + phaseOffset * 1.7) * 24.0;
                                    tiltMotion = Math.sin(t + phaseOffset * 1.3) * 25.0;
                                }
                                case 2 -> {
                                    panMotion = Math.sin(t * 0.75 + phaseOffset) * 70.0;
                                    tiltMotion = Math.cos(t * 0.75 + phaseOffset * 0.8) * 27.0;
                                }
                                default -> {
                                    panMotion = Math.cos(t * 0.5 + phaseOffset) * 58.0;
                                    tiltMotion = Math.sin(t + phaseOffset) * 19.0
                                            + Math.sin(t * 0.5 + phaseOffset) * 9.0;
                                }
                            }
                            pan += (int) Math.round(panMotion);
                            tilt = lowerSkyLaser
                                    ? (int) Math.min(-2, Math.round(downAngle + tiltMotion * 0.35))
                                    : (int) Math.round(downAngle + tiltMotion);
                        } else {
                            pan += (int) Math.round(beatWave * 18.0 + phraseWave * 7.0);
                            tilt = lowerSkyLaser
                                    ? (int) Math.min(-2, Math.round(downAngle
                                            + Math.cos(movementBeatPosition * Math.PI / 2.0 + phaseOffset) * 5.0
                                            + phraseWave * 3.0))
                                    : (int) Math.round(downAngle
                                            + Math.cos(movementBeatPosition * Math.PI / 2.0 + phaseOffset) * 7.0
                                            + phraseWave * 4.0);
                        }
                        SectionLook look = sectionLook(section);
                        int[] palette = look != null ? look.palette()
                                : new int[]{0x35C9FF, 0x8B5CF6, 0xEC4899, 0xFFD166, 0x22C55E, 0xF97316};
                        long colorStep = (long) Math.floor(movementBeatPosition / 2.0);
                        cueColor = palette[Math.floorMod((int) (colorStep + seed / 7), palette.length)];
                        cueBrightness = Math.max(44, Math.min(78, 48 + energy / 5));
                        liveBeamSize = Math.min(25, Math.max(15, beamSize));
                    }
                    Object settings = ctor.newInstance(true, false, 0, null, "",
                            trackingRange, cueBrightness, cueColor, 70,
                            liveBeamSize, Math.max(beamRange, 192), pan, tilt);
                    String signature = settings.toString();
                    String key = level.dimension().location() + ":spotlight:" + pos.asLong();
                    if (!signature.equals(LAST_SPOTLIGHT_STATE.get(key))) {
                        invoke(spotlight, "applySettings",
                                new Class<?>[]{settingsClass, BlockPos.class, boolean.class}, settings, pos, true);
                        LAST_SPOTLIGHT_STATE.put(key, signature);
                    }
                } else {
                    Object settings = ctor.newInstance(false, false, 0, null, "",
                            trackingRange, 0, 0x000000, 0, beamSize, beamRange, homePan, homeTilt);
                    String signature = settings.toString();
                    String key = level.dimension().location() + ":spotlight:" + pos.asLong();
                    if (!signature.equals(LAST_SPOTLIGHT_STATE.get(key))) {
                        invoke(spotlight, "applySettings",
                                new Class<?>[]{settingsClass, BlockPos.class, boolean.class}, settings, pos, true);
                        LAST_SPOTLIGHT_STATE.put(key, signature);
                    }
                }
            }
            warnedSpotlights = false;
        } catch (ClassNotFoundException missingSpotlights) {
            if (!warnedSpotlights) {
                BlockPartyMod.LOGGER.info("StageBox Tracking Spotlights not detected; Stage Lights still provide the show.");
                warnedSpotlights = true;
            }
        } catch (Throwable error) {
            if (!warnedSpotlights) {
                BlockPartyMod.LOGGER.warn("StageBox tracking spotlight cue could not be updated; regular lights are unaffected.", error);
                warnedSpotlights = true;
            }
        }
    }

    private static final Map<String, String> LAST_FOUNTAIN_STATE = new HashMap<>();

    private static int nearestFountainColor(ClassLoader loader, int rgb) throws Exception {
        Class<?> colorClass = Class.forName("com.example.stagebox.spark.SparkFountainColor", false, loader);
        Object[] colors = (Object[]) colorClass.getMethod("values").invoke(null);
        int bestId = 0;
        long bestDistance = Long.MAX_VALUE;
        // RAINBOW is a special effect, not a solid colour; do not select it as the nearest match.
        for (int i = 0; i < colors.length - 1; i++) {
            Object color = colors[i];
            int candidate = (int) colorClass.getMethod("rgb").invoke(color);
            long dr = ((rgb >> 16) & 255) - ((candidate >> 16) & 255);
            long dg = ((rgb >> 8) & 255) - ((candidate >> 8) & 255);
            long db = (rgb & 255) - (candidate & 255);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                bestId = i;
            }
        }
        return bestId;
    }

    private static int blendColor(int from, int to, double amount) {
        int r = (int) Math.round(((from >> 16) & 255) * (1.0 - amount) + ((to >> 16) & 255) * amount);
        int g = (int) Math.round(((from >> 8) & 255) * (1.0 - amount) + ((to >> 8) & 255) * amount);
        int b = (int) Math.round((from & 255) * (1.0 - amount) + (to & 255) * amount);
        return (r << 16) | (g << 8) | b;
    }

    private static boolean inside(BlockPos pos, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY
                && pos.getZ() >= minZ && pos.getZ() <= maxZ;
    }

    private static void invoke(Object target, String name, Class<?>[] signature, Object... args) throws Exception {
        Method method = target.getClass().getMethod(name, signature);
        method.invoke(target, args);
    }
}
