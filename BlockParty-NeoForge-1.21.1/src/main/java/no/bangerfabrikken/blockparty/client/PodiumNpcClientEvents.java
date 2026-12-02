package no.bangerfabrikken.blockparty.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.podium.PodiumNpcEntities;

@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PodiumNpcClientEvents {
    private PodiumNpcClientEvents() { }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(PodiumNpcEntities.PODIUM_NPC.get(), PodiumNpcRenderer::new);
    }
}
