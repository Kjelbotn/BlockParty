package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.arena.BlockPartyMenuTypes;
import no.bangerfabrikken.blockparty.arena.MusicVotingMenu;

/** Tall 9x7 inventory screen for the complete, single-page song selection menu. */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MusicVotingScreen extends AbstractContainerScreen<MusicVotingMenu> {
    private static final ResourceLocation CONTAINER_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/generic_54.png");

    public MusicVotingScreen(MusicVotingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 114 + MusicVotingMenu.ROWS * 18;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        // AbstractContainerScreen does not append slot tooltips automatically here.
        this.renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.blit(CONTAINER_TEXTURE, x, y, 0, 0, this.imageWidth, 17);
        for (int row = 0; row < MusicVotingMenu.ROWS; row++) {
            int textureV = 17 + Math.min(row, 5) * 18;
            graphics.blit(CONTAINER_TEXTURE, x, y + 17 + row * 18,
                    0, textureV, this.imageWidth, 18);
        }
        int footerY = y + 17 + MusicVotingMenu.ROWS * 18;
        graphics.blit(CONTAINER_TEXTURE, x, footerY, 0, 126, this.imageWidth, 96);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(BlockPartyMenuTypes.MUSIC_VOTING.get(), MusicVotingScreen::new);
    }
}
