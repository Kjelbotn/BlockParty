package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

/**
 * Optional StageBox bridge. Reflection is intentional: BlockParty remains loadable
 * when StageBox is not installed, and no StageBox classes leak into our signatures.
 */
final class StageBoxController {
    private static final String LIGHT = "com.example.stagebox.block.entity.StageLightBlockEntity";
    private static final String SPOTLIGHT = "com.example.stagebox.block.entity.TrackingSpotlightBlockEntity";
    private static final String SETTINGS = "com.example.stagebox.spotlight.TrackingSpotlightSettings";

    private static boolean warnedMissing;
    private static final Map<String, LightingState> ARENA_STATES = new HashMap<>();

    private record LightingState(String phase, long beat) { }

    private StageBoxController() { }

    static void tick(ServerLevel level, BlockPos floorA, BlockPos floorB,
                     BlockPos regionA, BlockPos regionB, String phase,
                     int bpm, UUID winnerId, ServerPlayer winner, long gameTick) {
        if (level == null || floorA == null || floorB == null) return;
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> lightClass = Class.forName(LIGHT, false, loader);
            Class<?> spotlightClass = Class.forName(SPOTLIGHT, false, loader);
            List<?> lights = (List<?>) lightClass.getMethod("getLoadedLights",
                    net.minecraft.world.level.Level.class).invoke(null, level);
            List<?> spotlights = (List<?>) spotlightClass.getMethod("getLoadedSpotlights",
                    net.minecraft.world.level.Level.class).invoke(null, level);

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

            String arenaKey = level.dimension().location() + ":"
                    + minX + "," + minY + "," + minZ + ":" + maxX + "," + maxY + "," + maxZ;
            LightingState previousState = ARENA_STATES.get(arenaKey);
            boolean countdown = "COUNTDOWN".equals(phase) || "TELEPORT_COUNTDOWN".equals(phase);
            boolean winnerShow = "FINISHING".equals(phase);
            boolean activeMatch = !"WAITING".equals(phase) && !countdown && !winnerShow;
            int baseColor = winnerShow ? 0xFFFF35 : countdown ? 0x16D9FF
                    : activeMatch ? 0x18B9E8 : 0x00D9C7;
            int beatColor = ((gameTick / Math.max(1, 1200 / Math.max(1, bpm))) & 1L) == 0
                    ? baseColor : (winnerShow ? 0xFF38C8 : countdown ? 0xFFFFFF : 0x22F0A8);
            long beat = bpm > 0 ? gameTick / Math.max(1, 1200 / bpm) : -1;
            boolean beatChanged = previousState == null || beat != previousState.beat();
            boolean stateChanged = previousState == null || !phase.equals(previousState.phase());

            for (Object light : lights) {
                BlockPos pos = (BlockPos) light.getClass().getMethod("getBlockPos").invoke(light);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                if ("WAITING".equals(phase)) {
                    // Lobby is deliberately dark. Keep lights off even if one is newly placed.
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, false, pos);
                    continue;
                }
                if (stateChanged || beatChanged) {
                    invoke(light, "setSyncWithSpeaker", new Class<?>[]{boolean.class, BlockPos.class, boolean.class},
                            false, pos, true);
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, true, pos);
                    invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, beatColor, pos);
                    invoke(light, "setBrightnessPercent", new Class<?>[]{int.class, BlockPos.class},
                            winnerShow ? 100 : countdown ? 90 : 78, pos);
                    invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class},
                            winnerShow ? 180 : countdown ? 125 : 100, pos);
                }
            }

            for (Object spotlight : spotlights) {
                BlockPos pos = (BlockPos) spotlight.getClass().getMethod("getBlockPos").invoke(spotlight);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                if (stateChanged || beatChanged) {
                    Object old = spotlight.getClass().getMethod("getSettings").invoke(spotlight);
                    Class<?> settingsClass = Class.forName(SETTINGS, false, loader);
                    Constructor<?> ctor = settingsClass.getConstructor(boolean.class, boolean.class, int.class,
                            UUID.class, String.class, int.class, int.class, int.class, int.class,
                            int.class, int.class, int.class, int.class);
                    int mode = winnerShow && winnerId != null ? 2 : activeMatch ? 1 : 0;
                    UUID targetId = winnerShow ? winnerId : null;
                    String targetName = winnerShow && winner != null ? winner.getGameProfile().getName() : "";
                    Object settings = ctor.newInstance(!"WAITING".equals(phase), false, mode, targetId, targetName,
                            (int) old.getClass().getMethod("trackingRangeBlocks").invoke(old),
                            (int) old.getClass().getMethod("rotationSpeedPercent").invoke(old), beatColor,
                            winnerShow ? 100 : 85,
                            (int) old.getClass().getMethod("beamSizePercent").invoke(old),
                            (int) old.getClass().getMethod("beamRangeBlocks").invoke(old),
                            (int) old.getClass().getMethod("homePanDegrees").invoke(old),
                            (int) old.getClass().getMethod("homeTiltDegrees").invoke(old));
                    invoke(spotlight, "applySettings",
                            new Class<?>[]{settingsClass, BlockPos.class, boolean.class}, settings, pos, true);
                }
            }

            if (stateChanged || beatChanged) {
                ARENA_STATES.put(arenaKey, new LightingState(phase, beat));
            }
            warnedMissing = false;
        } catch (ClassNotFoundException missing) {
            if (!warnedMissing) {
                BlockPartyMod.LOGGER.info("StageBox not detected; BlockParty stage lighting remains disabled.");
                warnedMissing = true;
            }
        } catch (Throwable error) {
            if (!warnedMissing) {
                BlockPartyMod.LOGGER.warn("StageBox integration encountered an error; BlockParty will continue without stage control.", error);
                warnedMissing = true;
            }
        }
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
