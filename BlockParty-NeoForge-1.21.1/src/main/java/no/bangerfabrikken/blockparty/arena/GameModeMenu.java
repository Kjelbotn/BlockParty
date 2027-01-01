package no.bangerfabrikken.blockparty.arena;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

/** Each player sets a preference; the registered majority selects the next match mode. */
final class GameModeMenu extends ChestMenu {
    private final Arena arena;
    private final SimpleContainer contents;

    GameModeMenu(int containerId, Inventory inventory, Arena arena, ServerPlayer viewer) {
        this(containerId, inventory, arena, new SimpleContainer(27), viewer);
    }

    private GameModeMenu(int containerId, Inventory inventory, Arena arena,
                         SimpleContainer contents, ServerPlayer viewer) {
        super(MenuType.GENERIC_9x3, containerId, inventory, contents, 3);
        this.arena = arena;
        this.contents = contents;

        ItemStack frame = pane(Items.BLACK_STAINED_GLASS_PANE);
        for (int slot = 0; slot < 27; slot++) {
            if (slot < 9 || slot >= 18 || slot % 9 == 0 || slot % 9 == 8) {
                contents.setItem(slot, frame.copy());
            }
        }

        Arena.GameMode current = arena.getPreferredGameMode(viewer.getUUID());
        boolean hasVoted = arena.hasGameModeVote(viewer.getUUID());
        int blockPartyVotes = arena.getGameModeVoteCount(Arena.GameMode.BLOCKPARTY);
        int memoryVotes = arena.getGameModeVoteCount(Arena.GameMode.MEMORY);
        int hardcoreVotes = arena.getGameModeVoteCount(Arena.GameMode.HARDCORE);
        int spleefVotes = arena.getGameModeVoteCount(Arena.GameMode.SPLEEF);
        add(4, Items.COMPASS, "Stem på spillmodus",
                "Flest stemmer vinner. Stemmer nullstilles etter hver match.");
        add(10, Items.BOOK, (hasVoted && current == Arena.GameMode.MEMORY ? "✓ " : "") + "Memory",
                "Husk riktig farge før gulvet blir grått. Tiden blir kortere utover i matchen. Stemmer: " + memoryVotes + ".");
        add(12, Items.NETHERITE_SHOVEL, (hasVoted && current == Arena.GameMode.SPLEEF ? "✓ " : "") + "Spleef",
                "Grav snøblokker under motstanderne. Siste spiller igjen vinner! Stemmer: " + spleefVotes + ".");
        add(14, Items.NETHER_STAR, (hasVoted && current == Arena.GameMode.BLOCKPARTY ? "✓ " : "") + "Standard",
                "BlockParty med målblokk i hånden. Stemmer: " + blockPartyVotes + ".");
        add(16, Items.IRON_SWORD, (hasVoted && current == Arena.GameMode.HARDCORE ? "✓ " : "") + "Hardcore",
                "Ingen målblokk i hånden. Følg målfargen på arena-skjermen. Stemmer: " + hardcoreVotes + ".");
    }

    private ItemStack pane(net.minecraft.world.item.Item item) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(" ").withStyle(ChatFormatting.RESET));
        return stack;
    }

    private void add(int slot, net.minecraft.world.item.Item item, String name, String description) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name)
                .withStyle(name.startsWith("✓ ") ? ChatFormatting.GREEN : ChatFormatting.YELLOW, ChatFormatting.BOLD));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal(description).withStyle(ChatFormatting.GRAY))));
        contents.setItem(slot, stack);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || clickType != ClickType.PICKUP || button != 0) return;
        Arena.GameMode selected = switch (slotId) {
            case 10 -> Arena.GameMode.MEMORY;
            case 12 -> Arena.GameMode.SPLEEF;
            case 14 -> Arena.GameMode.BLOCKPARTY;
            case 16 -> Arena.GameMode.HARDCORE;
            default -> null;
        };
        if (selected == null) return;
        serverPlayer.closeContainer();
        arena.setPreferredGameMode(serverPlayer, selected);
    }
}
