package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.network.MatchBossbarPayload;

/**
 * Renders the single BlockParty bossbar at the top of the screen.
 * The segmented fill uses the exact RGB supplied by the server, so all 16
 * Minecraft dye colours can be represented without vanilla bossbar limitations.
 */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class MatchBossbarController {
    private static final int BAR_WIDTH = 220;
    private static final int BAR_HEIGHT = 7;
    private static final int NOTCH_COUNT = 10;
    private static final int NOTCH_WIDTH = 2;

    private static boolean visible;
    private static String label = "";
    private static String timeText = "";
    private static int accentColor = 0xFFE45A;
    private static int progressUnits;

    private MatchBossbarController() { }

    public static void handle(MatchBossbarPayload payload) {
        visible = payload.visible();
        if (!visible) {
            label = "";
            timeText = "";
            progressUnits = 0;
            return;
        }

        label = safeText(payload.label(), 128);
        timeText = safeText(payload.timeText(), 24);
        accentColor = payload.accentColor() & 0xFFFFFF;
        progressUnits = Math.max(0, Math.min(1000, payload.progressUnits()));
    }

    private static String safeText(String text, int maxLength) {
        if (text == null) return "";
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!visible || minecraft.player == null || minecraft.level == null || minecraft.screen != null) return;

        Font font = minecraft.font;
        GuiGraphics gui = event.getGuiGraphics();
        int screenWidth = minecraft.getWindow().getGuiScaledWidth();

        String labelText = label;
        String time = timeText;
        String separator = labelText.isEmpty() || time.isEmpty() ? "" : "  ·  ";
        int separatorWidth = font.width(separator);
        int textWidth = font.width(labelText) + separatorWidth + font.width(time);
        int textLeft = Math.max(4, (screenWidth - textWidth) / 2);
        int textY = 8;

        if (!labelText.isEmpty()) {
            gui.drawString(font, labelText, textLeft, textY, accentColor, true);
        }
        int cursor = textLeft + font.width(labelText);
        if (!separator.isEmpty()) {
            gui.drawString(font, separator, cursor, textY, 0xFFFFFFFF, true);
            cursor += separatorWidth;
        }
        if (!time.isEmpty()) {
            gui.drawString(font, time, cursor, textY, 0xFFFFFFFF, true);
        }

        int barLeft = (screenWidth - BAR_WIDTH) / 2;
        int barTop = 21;
        int filledWidth = Math.max(0, Math.min(BAR_WIDTH,
                Math.round(BAR_WIDTH * (progressUnits / 1000.0F))));

        // A clean notched bar, inspired by vanilla's bossbar but fully RGB-controlled.
        gui.fill(barLeft - 1, barTop - 1, barLeft + BAR_WIDTH + 1, barTop + BAR_HEIGHT + 1, 0xA5000000);
        gui.fill(barLeft, barTop, barLeft + BAR_WIDTH, barTop + BAR_HEIGHT, 0xFF353941);
        if (filledWidth > 0) {
            gui.fill(barLeft, barTop, barLeft + filledWidth, barTop + BAR_HEIGHT, 0xFF000000 | accentColor);
            gui.fill(barLeft, barTop, barLeft + filledWidth, barTop + 1, 0x66000000 | accentColor);
        }

        for (int notch = 1; notch < NOTCH_COUNT; notch++) {
            int x = barLeft + (BAR_WIDTH * notch / NOTCH_COUNT);
            gui.fill(x - NOTCH_WIDTH / 2, barTop, x + (NOTCH_WIDTH + 1) / 2, barTop + BAR_HEIGHT, 0xBB20232B);
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        visible = false;
        label = "";
        timeText = "";
        progressUnits = 0;
    }
}
