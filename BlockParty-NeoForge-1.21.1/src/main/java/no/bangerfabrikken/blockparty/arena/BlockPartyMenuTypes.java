package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import no.bangerfabrikken.blockparty.BlockPartyMod;

/** Registered menu types used by BlockParty's custom inventory screens. */
public final class BlockPartyMenuTypes {
    private static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, BlockPartyMod.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<MusicVotingMenu>> MUSIC_VOTING =
            MENU_TYPES.register("music_voting",
                    () -> IMenuTypeExtension.create(MusicVotingMenu::createClientMenu));

    private BlockPartyMenuTypes() { }

    public static void register(IEventBus modEventBus) {
        MENU_TYPES.register(modEventBus);
    }
}
