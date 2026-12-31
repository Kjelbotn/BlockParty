package no.bangerfabrikken.blockparty.arena;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative, non-transferable 9x8 menu for the complete BlockParty song list. */
public final class MusicVotingMenu extends AbstractContainerMenu {
    public static final int ROWS = 8;
    private static final int COLUMNS = 9;
    private static final int FIRST_TRACK_ROW = 1;
    private static final int MAX_VISIBLE_TRACKS = 36;
    private static final int RANDOM_VOTE_SLOT = 4;
    private static final int MODE_HEADER_SLOT = 49;
    private static final int BLOCKPARTY_MODE_SLOT = 56;
    private static final int MEMORY_MODE_SLOT = 58;
    private static final int HARDCORE_MODE_SLOT = 60;
    private static final int HELP_SLOT = 67;

    private final Arena arena;
    private final SimpleContainer songContainer;
    private final UUID viewerId;
    private final Map<Integer, String> trackBySlot = new HashMap<>();

    MusicVotingMenu(int containerId, Inventory inventory, Arena arena, ServerPlayer viewer) {
        this(containerId, inventory, arena, viewer.getUUID(), new SimpleContainer(ROWS * COLUMNS));
    }

    private MusicVotingMenu(int containerId, Inventory inventory, Arena arena,
                            UUID viewerId, SimpleContainer container) {
        super(BlockPartyMenuTypes.MUSIC_VOTING.get(), containerId);
        this.arena = arena;
        this.viewerId = viewerId;
        this.songContainer = container;
        addSongSlots();
        addPlayerInventorySlots(inventory);
        if (arena != null && viewerId != null) refreshContents();
    }

    public static MusicVotingMenu createClientMenu(int containerId, Inventory inventory,
                                                   RegistryFriendlyByteBuf extraData) {
        return new MusicVotingMenu(containerId, inventory, null, null,
                new SimpleContainer(ROWS * COLUMNS));
    }

    private void addSongSlots() {
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int slotIndex = row * COLUMNS + column;
                this.addSlot(new Slot(songContainer, slotIndex,
                        8 + column * 18, 18 + row * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return false;
                    }
                });
            }
        }
    }

    private void addPlayerInventorySlots(Inventory inventory) {
        int inventoryTop = 18 + ROWS * 18 + 13;
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                this.addSlot(new Slot(inventory, column + row * 9 + 9,
                        8 + column * 18, inventoryTop + row * 18));
            }
        }
        int hotbarY = inventoryTop + 58;
        for (int column = 0; column < 9; column++) {
            this.addSlot(new Slot(inventory, column,
                    8 + column * 18, hotbarY));
        }
    }

    private static int getDisplayedMatchSeconds(MusicTrackManager.Track track) {
        return Math.max(1, (int) Math.round(track.durationSeconds()));
    }

    private static String formatDuration(int seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    void refreshContents() {
        if (arena == null || viewerId == null) return;
        songContainer.clearContent();
        trackBySlot.clear();
        List<MusicTrackManager.Track> tracks =
                new ArrayList<>(MusicTrackManager.getTracks(arena.getId()));
        Collator norwegianCollator = Collator.getInstance(Locale.forLanguageTag("nb-NO"));
        tracks.sort((first, second) -> {
            int titleOrder = norwegianCollator.compare(first.name(), second.name());
            if (titleOrder != 0) return titleOrder;
            int artistOrder = norwegianCollator.compare(first.artist(), second.artist());
            return artistOrder != 0 ? artistOrder : first.id().compareTo(second.id());
        });

        int count = Math.min(tracks.size(), MAX_VISIBLE_TRACKS);
        String selectedTrack = arena.getPlayerMusicVote(viewerId);
        for (int i = 0; i < count; i++) {
            MusicTrackManager.Track track = tracks.get(i);
            int row = i / COLUMNS;
            int rowCount = Math.min(COLUMNS, count - row * COLUMNS);
            int firstColumn = (COLUMNS - rowCount) / 2;
            int column = i % COLUMNS;
            int slot = (FIRST_TRACK_ROW + row) * COLUMNS + firstColumn + column;
            trackBySlot.put(slot, track.id());

            ItemStack icon = new ItemStack(i % 2 == 0 ? Items.YELLOW_CONCRETE : Items.LIME_CONCRETE);
            boolean selected = track.id().equals(selectedTrack);
            MutableComponent trackTitle = Component.literal(selected ? "✓ " : "")
                    .append(MusicTrackManager.displayNameComponent(track.name()));
            icon.set(DataComponents.CUSTOM_NAME, trackTitle
                    .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.YELLOW));

            List<String> voterNames = arena.getTrackVoterNames(track.id());
            String votersText = voterNames.isEmpty() ? "Ingen" : String.join(", ", voterNames);
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Artist: " + track.artist()).withStyle(ChatFormatting.GRAY),
                    Component.literal(formatDuration(getDisplayedMatchSeconds(track))).withStyle(ChatFormatting.YELLOW),
                    Component.literal("Stemmer: " + votersText).withStyle(ChatFormatting.YELLOW),
                    Component.literal(selected ? "DITT NÅVÆRENDE VALG" : "Klikk for å stemme eller bytte valg")
                            .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
            )));
            songContainer.setItem(slot, icon);
        }

        ItemStack randomSong = new ItemStack(Items.ENDER_PEARL);
        boolean randomSelected = Arena.RANDOM_MUSIC_VOTE.equals(selectedTrack);
        randomSong.set(DataComponents.CUSTOM_NAME,
                Component.literal((randomSelected ? "✓ " : "") + "RANDOM SANG")
                        .withStyle(randomSelected ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE));
        randomSong.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Stemmer: " + arena.getRandomMusicVoteCount()).withStyle(ChatFormatting.YELLOW),
                Component.literal("La BlockParty trekke en tilfeldig sang").withStyle(ChatFormatting.GRAY),
                Component.literal(randomSelected ? "DITT NÅVÆRENDE VALG" : "Klikk for å stemme eller bytte valg")
                        .withStyle(randomSelected ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE)
        )));
        songContainer.setItem(RANDOM_VOTE_SLOT, randomSong);

        ItemStack modeHeader = new ItemStack(Items.COMPASS);
        modeHeader.set(DataComponents.CUSTOM_NAME,
                Component.literal("SPILLMODUS").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        modeHeader.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Velg spillmodus for neste match").withStyle(ChatFormatting.GRAY)
        )));
        songContainer.setItem(MODE_HEADER_SLOT, modeHeader);

        Arena.GameMode selectedMode = arena.getPreferredGameMode(viewerId);
        boolean hasModeVote = arena.hasGameModeVote(viewerId);
        addModeVote(BLOCKPARTY_MODE_SLOT, Items.NETHER_STAR, "BLOCKPARTY",
                Arena.GameMode.BLOCKPARTY, selectedMode, hasModeVote);
        addModeVote(MEMORY_MODE_SLOT, Items.BOOK, "MEMORY MODE",
                Arena.GameMode.MEMORY, selectedMode, hasModeVote);
        addModeVote(HARDCORE_MODE_SLOT, Items.IRON_SWORD, "HARDCORE MODE",
                Arena.GameMode.HARDCORE, selectedMode, hasModeVote);

        ItemStack help = new ItemStack(Items.PAPER);
        help.set(DataComponents.CUSTOM_NAME,
                Component.literal("SANGAVSTEMNING").withStyle(ChatFormatting.YELLOW));
        help.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Velg en sang øverst.").withStyle(ChatFormatting.GRAY),
                Component.literal("Du kan endre stemmen opptil tre ganger.").withStyle(ChatFormatting.GRAY)
        )));
        songContainer.setItem(HELP_SLOT, help);
    }

    private void addModeVote(int slot, net.minecraft.world.item.Item item, String name,
                             Arena.GameMode mode, Arena.GameMode selectedMode, boolean hasModeVote) {
        boolean selected = hasModeVote && selectedMode == mode;
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal((selected ? "✓ " : "") + name)
                .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Stemmer: " + arena.getGameModeVoteCount(mode)).withStyle(ChatFormatting.YELLOW),
                Component.literal("Klikk for å stemme").withStyle(ChatFormatting.GRAY)
        )));
        songContainer.setItem(slot, stack);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || arena == null || viewerId == null) return;
        if (clickType != ClickType.PICKUP || button != 0) return;
        if (slotId == BLOCKPARTY_MODE_SLOT || slotId == MEMORY_MODE_SLOT || slotId == HARDCORE_MODE_SLOT) {
            Arena.GameMode mode = switch (slotId) {
                case BLOCKPARTY_MODE_SLOT -> Arena.GameMode.BLOCKPARTY;
                case MEMORY_MODE_SLOT -> Arena.GameMode.MEMORY;
                default -> Arena.GameMode.HARDCORE;
            };
            arena.setPreferredGameMode(serverPlayer, mode);
            refreshContents();
            broadcastChanges();
            return;
        }
        if (slotId == RANDOM_VOTE_SLOT) {
            if (!arena.voteRandomMusic(serverPlayer)) {
                refreshContents();
                broadcastChanges();
            }
            return;
        }
        String trackId = trackBySlot.get(slotId);
        if (trackId == null) return;
        if (!arena.voteMusic(serverPlayer, trackId)) {
            refreshContents();
            broadcastChanges();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
