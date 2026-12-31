package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.ChatFormatting;
import net.minecraft.network.chat.Component;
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

        int count = Math.max(1, Math.min(MAX_SEGMENTS, totalSegments));
        int filled = Math.max(0, Math.min(count, activeSegments));

        // Use the same small Minecraft pixel-square glyphs as the live target-color timer.
        // This keeps both countdowns visually consistent and avoids the chunky tile look.
        Component indicator = Component.literal("■".repeat(filled)).withStyle(ChatFormatting.YELLOW)
                .append(Component.literal("■".repeat(count - filled)).withStyle(ChatFormatting.DARK_GRAY));

        GuiGraphics gui = event.getGuiGraphics();
        int width = minecraft.font.width(indicator);
        int left = (minecraft.getWindow().getGuiScaledWidth() - width) / 2;
        int top = minecraft.getWindow().getGuiScaledHeight() - 70;
        gui.drawString(minecraft.font, indicator, left, top, 0xFFFFFFFF, true);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        visible = false;
        totalSegments = 0;
        activeSegments = 0;
    }
}
