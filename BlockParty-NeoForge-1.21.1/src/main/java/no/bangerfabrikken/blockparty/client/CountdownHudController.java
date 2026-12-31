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

/** Draws a soft, segmented BlockParty countdown at the former action-bar position. */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class CountdownHudController {
    private static final int MAX_SEGMENTS = 10;
    private static final int SEGMENT_WIDTH = 15;
    private static final int SEGMENT_HEIGHT = 8;
    private static final int SEGMENT_GAP = 4;
    private static final int ACTIVE_COLOR = 0xFFFFE45A;
    private static final int ACTIVE_HIGHLIGHT = 0xFFFFF3B0;
    private static final int ELAPSED_COLOR = 0xFF656A70;
    private static final int OUTLINE_COLOR = 0xFF20242B;
    private static final int SHADOW_COLOR = 0x55000000;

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
        int top = minecraft.getWindow().getGuiScaledHeight() - 70;

        for (int i = 0; i < count; i++) {
            int x = left + i * (SEGMENT_WIDTH + SEGMENT_GAP);
            int color = i < activeSegments ? ACTIVE_COLOR : ELAPSED_COLOR;

            // A soft pixel-pill silhouette instead of a hard rectangular tile.
            fillRounded(gui, x - 1, top + 1, SEGMENT_WIDTH + 2, SEGMENT_HEIGHT + 2, SHADOW_COLOR);
            fillRounded(gui, x - 1, top - 1, SEGMENT_WIDTH + 2, SEGMENT_HEIGHT + 2, OUTLINE_COLOR);
            fillRounded(gui, x, top, SEGMENT_WIDTH, SEGMENT_HEIGHT, color);

            if (i < activeSegments) {
                gui.fill(x + 3, top + 1, x + SEGMENT_WIDTH - 3, top + 2, ACTIVE_HIGHLIGHT);
            }
        }
    }

    private static void fillRounded(GuiGraphics gui, int x, int y, int width, int height, int color) {
        if (width < 5 || height < 5) {
            gui.fill(x, y, x + width, y + height, color);
            return;
        }

        // Two-pixel clipped corners create rounded ends while retaining Minecraft's pixel style.
        gui.fill(x + 2, y, x + width - 2, y + 1, color);
        gui.fill(x + 1, y + 1, x + width - 1, y + height - 1, color);
        gui.fill(x + 2, y + height - 1, x + width - 2, y + height, color);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        visible = false;
        totalSegments = 0;
        activeSegments = 0;
    }
}
