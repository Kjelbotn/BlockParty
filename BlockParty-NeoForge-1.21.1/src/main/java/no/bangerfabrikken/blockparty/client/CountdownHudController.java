package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.network.CountdownHudPayload;

/** Draws the segmented BlockParty countdown at the former action-bar position. */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class CountdownHudController {
    private static final int MAX_SEGMENTS = 10;
    private static final int SEGMENT_WIDTH = 8;
    private static final int SEGMENT_HEIGHT = 4;
    private static final int SEGMENT_GAP = 3;
    private static final int ACTIVE_COLOR = 0xFFFFE34D;
    private static final int ELAPSED_COLOR = 0xFF777777;
    private static final int OUTLINE_COLOR = 0xFF202020;

    private static boolean visible;
    private static int totalSegments;
    private static int activeSegments;

    private CountdownHudController() { }

    public static void handle(CountdownHudPayload payload) {
        visible = payload.visible();
        if (!visible) {
            totalSegments = 0;
            activeSegments = 0;
            return;
        }

        totalSegments = Math.max(1, Math.min(MAX_SEGMENTS, payload.totalSegments()));
        activeSegments = Math.max(0, Math.min(totalSegments, payload.activeSegments()));
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!visible || minecraft.player == null || minecraft.level == null || minecraft.screen != null) return;

        GuiGraphics gui = event.getGuiGraphics();
        int count = Math.max(1, Math.min(MAX_SEGMENTS, totalSegments));
        int totalWidth = count * SEGMENT_WIDTH + (count - 1) * SEGMENT_GAP;
        int left = (minecraft.getWindow().getGuiScaledWidth() - totalWidth) / 2;
        // Align the strip to the same horizontal baseline as the old action-bar countdown.
        int top = minecraft.getWindow().getGuiScaledHeight() - 70;

        for (int i = 0; i < count; i++) {
            int x = left + i * (SEGMENT_WIDTH + SEGMENT_GAP);
            gui.fill(x - 1, top - 1, x + SEGMENT_WIDTH + 1, top + SEGMENT_HEIGHT + 1, OUTLINE_COLOR);
            gui.fill(x, top, x + SEGMENT_WIDTH, top + SEGMENT_HEIGHT,
                    i < activeSegments ? ACTIVE_COLOR : ELAPSED_COLOR);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        visible = false;
        totalSegments = 0;
        activeSegments = 0;
    }
}
