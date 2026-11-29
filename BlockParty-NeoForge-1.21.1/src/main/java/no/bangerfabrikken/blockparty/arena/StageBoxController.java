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
                     BlockPos regionA, BlockPos regionB, String phase,
                     int bpm, int beatOffsetTicks, int preMatchCountdownElapsedTicks,
                     String trackId, UUID winnerId, ServerPlayer winner, long gameTick) {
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
            boolean playablePhase = "PREPARE".equals(phase)
                    || "MEMORY_REVEAL".equals(phase) || "MEMORY_FIND".equals(phase);
            boolean preMatchSequence = preMatchCountdownElapsedTicks >= 0
                    && preMatchCountdownElapsedTicks < 100;
            boolean showActive = playablePhase || preMatchSequence;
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
                long gateElapsedTicks = Math.max(0L, gameTick - beatOffsetTicks);
                long gateCycle = (long) Math.floor(gateElapsedTicks / (gateBeatTicks * 8.0));
                boolean fixtureShowActive = preMatchSequence || (showActive && Math.floorMod(seed + (int) gateCycle, 5) < 3);

                // Never allow StageBox's own speaker/audio synchronization to drive BlockParty lights.
                invoke(light, "setSyncWithSpeaker",
                        new Class<?>[]{boolean.class, BlockPos.class, boolean.class}, false, pos, true);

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

                // Dåseduft i luften has a hand-authored cue sheet, timed from the actual
                // client playback clock. The callouts are accented independently of BPM.
                if ("daseduft_i_luften".equals(trackId)) {
                    applyDaseduftCue(light, pos, key, seed, gameTick);
                    continue;
                }

                // Stable position-derived offsets give every fixture its own movement and pulse timing.
                double beatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
                // Beat zero is the first measured musical transient, not necessarily
                // the first audio sample. Fractional BPM timing remains unrounded.
                long elapsedBeatTicks = gameTick - beatOffsetTicks;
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
                int brightness = (int) Math.round(26 + breath * 9 + beatPulse * 43);
                brightness = Math.max(24, Math.min(80, brightness));

                int previousBrightness = LAST_BRIGHTNESS.getOrDefault(key, 0);
                int smoothedBrightness = previousBrightness + Math.max(-55, Math.min(35, brightness - previousBrightness));
                LAST_BRIGHTNESS.put(key, smoothedBrightness);
                invoke(light, "setBrightnessPercent",
                        new Class<?>[]{int.class, BlockPos.class}, smoothedBrightness, pos);

                // Use a restrained concert palette instead of unrestricted random hues.
                // Every four beats the palette advances; fixture offsets keep the stage varied.
                long colorCycle = Math.max(0L, beatIndex) / 4L;
                int paletteIndex = Math.floorMod((int) (colorCycle + seed / 3), CONCERT_PALETTE.length);
                // Keep the full concert palette during the winner presentation too.
                // Only the dedicated winner-tracking spotlight uses the gold accent.
                int animatedColor = CONCERT_PALETTE[paletteIndex];
                int previousColor = LAST_COLOR.getOrDefault(key, animatedColor);
                int blendedColor = blendColor(previousColor, animatedColor, 0.72);
                LAST_COLOR.put(key, blendedColor);
                invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, blendedColor, pos);

                // StageBox's native Rotate / Sparkle / Orbit modes are distributed by
                // fixture and changed on four-bar phrases to create concert-style sections.
                long phraseIndex = Math.max(0L, beatIndex) / 16L;
                long movementCycle = phraseIndex + Math.floorMod(seed, 3);
                // StageBox's native Rotate / Sparkle / Orbit modes are assigned in
                // staggered groups, then change together on musical 4-bar phrases.
                int effectMode = Math.floorMod((int) (seed + movementCycle), 3);
                int speed = 12 + Math.floorMod(seed * 3 + (int) movementCycle * 5, 17); // 12–28%
                invoke(light, "setEffectMode", new Class<?>[]{int.class, BlockPos.class}, effectMode, pos);
                invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class}, speed, pos);
                boolean wideSpread = Math.floorMod(seed + (int) (movementCycle / 2L), 2) == 0;
                invoke(light, "setDiscoWideSpread", new Class<?>[]{boolean.class, BlockPos.class},
                        wideSpread, pos);
                invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class},
                        18 + (seed % 4) * 3, pos);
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
            boolean showActive = ("PREPARE".equals(phase)
                    || "MEMORY_REVEAL".equals(phase) || "MEMORY_FIND".equals(phase))
                    && preMatchCountdownElapsedTicks < 0;
            double fountainBeatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
            long fountainElapsed = Math.max(0L, gameTick - beatOffsetTicks);
            long fountainBeat = (long) Math.floor(fountainElapsed / fountainBeatTicks);
            long fountainBar = fountainBeat / 4L;
            for (Object fountain : fountains) {
                BlockPos pos = (BlockPos) fountain.getClass().getMethod("getBlockPos").invoke(fountain);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                managedFountains++;
                String key = level.dimension().location() + ":fountain:" + pos.asLong();
                boolean enabled = showActive;
                if ("daseduft_i_luften".equals(trackId)) {
                    int songSecond = (int) (gameTick / 20L);
                    enabled = showActive && songSecond < 168
                            && (songSecond < 60 || songSecond >= 60 && songSecond < 168);
                }
                int paletteIndex = Math.floorMod((int) (fountainBar + pos.hashCode()), CONCERT_PALETTE.length);
                int fountainColor = nearestFountainColor(loader, CONCERT_PALETTE[paletteIndex]);
                int seed = Math.floorMod(pos.hashCode(), 10_000);
                // Rotate through all ten native spark patterns on 4-bar phrases.
                int mode = Math.floorMod((int) (fountainBar / 4L + seed), 10);
                int intensity = enabled ? (Math.floorMod((int) fountainBeat, 4) == 0 ? 76 : 56 + seed % 9) : 0;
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
                if (cueActive) {
                    double dx = centerX + 0.5 - (pos.getX() + 0.5);
                    double dz = centerZ + 0.5 - (pos.getZ() + 0.5);
                    int pan = (int) Math.round(Math.toDegrees(Math.atan2(dx, dz)));
                    double horizontalDistance = Math.max(1.0, Math.sqrt(dx * dx + dz * dz));
                    double downAngle = Math.toDegrees(Math.atan2(pos.getY() - floorY, horizontalDistance));
                    int elapsed = preMatchCountdownElapsedTicks;
                    // Hold the beam on the floor for three seconds, then lift it
                    // progressively until it points almost vertically skyward.
                    double liftProgress = Math.max(0.0, Math.min(1.0, (elapsed - 60) / 39.0));
                    int tilt = (int) Math.round(downAngle + (-82.0 - downAngle) * liftProgress);
                    int cueColor = elapsed < 60 ? 0x35C9FF : 0xB56CFF;
                    int cueBrightness = elapsed < 60 ? 72 : 86;
                    Object settings = ctor.newInstance(true, false, 0, null, "",
                            trackingRange, cueBrightness, cueColor, 70,
                            Math.max(beamSize, 30), Math.max(beamRange, 192), pan, tilt);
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

    private static void applyDaseduftCue(Object light, BlockPos pos, String key,
                                          int seed, long playbackTicks) throws Exception {
        double seconds = Math.max(0.0, playbackTicks / 20.0);
        // Cue-sheet sections: intro, verses, choruses, sax solos and outro.
        int color;
        int mode;
        int speed;
        int brightness;
        int beam;
        boolean wide;
        if (seconds < 8.79) { color=0x35C9FF; mode=0; speed=18; brightness=42; beam=18; wide=false; }
        else if (seconds < 33.40) { color=0x22C55E; mode=1; speed=15; brightness=48; beam=22; wide=false; }
        else if (seconds < 35.71) { color=0xFFD166; mode=2; speed=27; brightness=94; beam=12; wide=false; }
        else if (seconds < 60.92) { color=0xEC4899; mode=2; speed=24; brightness=82; beam=30; wide=true; }
        else if (seconds < 68.06) { color=0x8B5CF6; mode=1; speed=29; brightness=88; beam=36; wide=true; }
        else if (seconds < 92.29) { color=0x22C55E; mode=0; speed=17; brightness=50; beam=22; wide=false; }
        else if (seconds < 94.58) { color=0xFFD166; mode=2; speed=28; brightness=96; beam=12; wide=false; }
        else if (seconds < 120.11) { color=0xEC4899; mode=2; speed=25; brightness=84; beam=32; wide=true; }
        else if (seconds < 122.97) { color=0xFFD166; mode=1; speed=30; brightness=98; beam=12; wide=false; }
        else if (seconds < 146.97) { color=0xF97316; mode=2; speed=27; brightness=92; beam=34; wide=true; }
        else if (seconds < 154.26) { color=0xEC4899; mode=2; speed=30; brightness=96; beam=38; wide=true; }
        else if (seconds < 168.0) { color=0x8B5CF6; mode=1; speed=28; brightness=88; beam=40; wide=true; }
        else {
            invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class}, 0, pos);
            invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, false, pos);
            LAST_BRIGHTNESS.put(key, 0);
            return;
        }

        // Distinct fixture offsets create a moving, multi-colour stage rather than a wall of identical beams.
        int fixtureColor = switch (Math.floorMod(seed / 7, 4)) {
            case 0 -> color;
            case 1 -> blendColor(color, 0x35C9FF, 0.28);
            case 2 -> blendColor(color, 0xFFFFFF, 0.18);
            default -> blendColor(color, 0x8B5CF6, 0.24);
        };
        boolean vocalHit = nearCue(seconds, 0.28) || nearCue(seconds, 0.86)
                || nearCue(seconds, 1.35) || nearCue(seconds, 33.40)
                || nearCue(seconds, 34.21) || nearCue(seconds, 35.04)
                || nearCue(seconds, 92.29) || nearCue(seconds, 93.08)
                || nearCue(seconds, 93.83) || nearCue(seconds, 120.11)
                || nearCue(seconds, 121.01) || nearCue(seconds, 121.98);
        boolean finalHit = nearCue(seconds, 168.0);
        int pulse = vocalHit ? 100 : brightness + (int) Math.round(8.0 * Math.sin(seconds * 2.8 + seed));
        invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, true, pos);
        invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class},
                Math.min(100, pulse), pos);
        invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, fixtureColor, pos);
        invoke(light, "setEffectMode", new Class<?>[]{int.class, BlockPos.class}, mode, pos);
        invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class},
                Math.max(10, Math.min(35, speed + Math.floorMod(seed, 5) - 2)), pos);
        invoke(light, "setDiscoWideSpread", new Class<?>[]{boolean.class, BlockPos.class}, wide, pos);
        invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class},
                Math.min(50, beam + Math.floorMod(seed, 4) * 2), pos);
        invoke(light, "setBeamRangeBlocks", new Class<?>[]{int.class, BlockPos.class},
                160 + Math.floorMod(seed, 4) * 16, pos);
        LAST_BRIGHTNESS.put(key, pulse);
        LAST_COLOR.put(key, fixtureColor);
    }

    private static boolean nearCue(double seconds, double cueSeconds) {
        return Math.abs(seconds - cueSeconds) <= 0.16;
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
