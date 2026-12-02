package no.bangerfabrikken.blockparty.podium;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import no.bangerfabrikken.blockparty.BlockPartyMod;

public final class PodiumNpcEntities {
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, BlockPartyMod.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<PodiumNpcEntity>> PODIUM_NPC =
            ENTITY_TYPES.register("podium_npc", () -> EntityType.Builder
                    .of(PodiumNpcEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .build("podium_npc"));

    private PodiumNpcEntities() { }

    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
