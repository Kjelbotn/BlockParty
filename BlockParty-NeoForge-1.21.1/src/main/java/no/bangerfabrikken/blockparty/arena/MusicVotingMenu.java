package no.bangerfabrikken.blockparty.arena;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative, non-transferable chest GUI with a horizontal row of song choices. */
final class MusicVotingMenu extends ChestMenu {
    private static final int ROWS = 6;
    private static final int FIRST_ROW = 1;
    private static final int MAX_COLUMNS = 9;
    private static final int TRACKS_PER_PAGE = 36;
    private static final int PREVIOUS_PAGE_SLOT = 45;
    private static final int NEXT_PAGE_SLOT = 46;
    private static final int PAGE_INFO_SLOT = 53;
    private int page = 0;
    private final Arena arena;
    private final SimpleContainer songContainer;
    private final UUID viewerId;
    private final Map<Integer, String> trackBySlot = new HashMap<>();

    MusicVotingMenu(int containerId, Inventory inventory, Arena arena, ServerPlayer viewer) {
        this(containerId, inventory, arena, viewer.getUUID(), new SimpleContainer(ROWS * 9));
    }

    private MusicVotingMenu(int containerId, Inventory inventory, Arena arena, UUID viewerId, SimpleContainer container) {
        super(MenuType.GENERIC_9x6, containerId, inventory, container, ROWS);
        this.arena = arena;
        this.viewerId = viewerId;
        this.songContainer = container;
        refreshContents();
    }

    private static int getDisplayedMatchSeconds(MusicTrackManager.Track track) {
        return Math.max(1, (int) Math.round(track.durationSeconds()));
    }

    private static String formatDuration(int seconds) {
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    void refreshContents() {
        songContainer.clearContent();
        trackBySlot.clear();
        List<MusicTrackManager.Track> tracks = new ArrayList<>(MusicTrackManager.getTracks(arena.getId()));
        Collator norwegianCollator = Collator.getInstance(Locale.forLanguageTag("nb-NO"));
        tracks.sort((first, second) -> {
            int titleOrder = norwegianCollator.compare(first.name(), second.name());
            if (titleOrder != 0) return titleOrder;
            int artistOrder = norwegianCollator.compare(first.artist(), second.artist());
            return artistOrder != 0 ? artistOrder : first.id().compareTo(second.id());
        });
        int pageCount = Math.max(1, (tracks.size() + TRACKS_PER_PAGE - 1) / TRACKS_PER_PAGE);
        page = Math.max(0, Math.min(page, pageCount - 1));
        int startIndex = page * TRACKS_PER_PAGE;
        int count = Math.min(TRACKS_PER_PAGE, tracks.size() - startIndex);
        String selectedTrack = arena.getPlayerMusicVote(viewerId);

        for (int i = 0; i < count; i++) {
            MusicTrackManager.Track track = tracks.get(startIndex + i);
            int row = i / MAX_COLUMNS;
            int rowCount = Math.min(MAX_COLUMNS, count - row * MAX_COLUMNS);
            int firstColumn = (9 - rowCount) / 2;
            int column = i % MAX_COLUMNS;
            int slot = (FIRST_ROW + row) * 9 + firstColumn + column;
            trackBySlot.put(slot, track.id());

            ItemStack icon = new ItemStack(i % 2 == 0 ? Items.YELLOW_CONCRETE : Items.LIME_CONCRETE);
            boolean selected = track.id().equals(selectedTrack);
            MutableComponent trackTitle = Component.literal(selected ? "✓ " : "")
                    .append(MusicTrackManager.displayNameComponent(track.name()));
            icon.set(DataComponents.CUSTOM_NAME, trackTitle
                    .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.YELLOW));

            List<String> voterNames = arena.getTrackVoterNames(track.id());
            String votersText = voterNames.isEmpty() ? "Ingen" : String.join(", ", voterNames);
            int matchSeconds = getDisplayedMatchSeconds(track);
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Artist: " + track.artist())
                            .withStyle(ChatFormatting.GRAY),
                    Component.literal(formatDuration(matchSeconds))
                            .withStyle(ChatFormatting.YELLOW),
                    Component.literal("Stemmer: " + votersText)
                            .withStyle(ChatFormatting.YELLOW),
                    Component.literal(selected ? "DITT NÅVÆRENDE VALG" : "Klikk for å stemme eller bytte valg")
                            .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.YELLOW)
            )));
            songContainer.setItem(slot, icon);
        }

        ItemStack previousPage = new ItemStack(Items.ARROW);
        previousPage.set(DataComponents.CUSTOM_NAME, Component.literal("Forrige side")
                .withStyle(page > 0 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        previousPage.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Bla til forrige side").withStyle(ChatFormatting.GRAY))));
        songContainer.setItem(PREVIOUS_PAGE_SLOT, previousPage);

        ItemStack nextPage = new ItemStack(Items.ARROW);
        nextPage.set(DataComponents.CUSTOM_NAME, Component.literal("Neste side")
                .withStyle(page + 1 < pageCount ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        nextPage.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Bla til neste side").withStyle(ChatFormatting.GRAY))));
        songContainer.setItem(NEXT_PAGE_SLOT, nextPage);

        ItemStack pageInfo = new ItemStack(Items.PAPER);
        pageInfo.set(DataComponents.CUSTOM_NAME, Component.literal("Side " + (page + 1) + " / " + pageCount)
                .withStyle(ChatFormatting.AQUA));
        pageInfo.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal(tracks.size() + " sanger totalt").withStyle(ChatFormatting.GRAY))));
        songContainer.setItem(PAGE_INFO_SLOT, pageInfo);

        // Three game-mode choices share the bottom row; the heading sits above songs.
        Arena.GameMode selectedMode = arena.getPreferredGameMode(viewerId);
        boolean hasModeVote = arena.hasGameModeVote(viewerId);
        addModeVote(47, Items.NETHER_STAR, "BLOCKPARTY", Arena.GameMode.BLOCKPARTY, selectedMode, hasModeVote);
        addModeVote(49, Items.BOOK, "MEMORY MODE", Arena.GameMode.MEMORY, selectedMode, hasModeVote);
        addModeVote(51, Items.IRON_SWORD, "HARDCORE MODE", Arena.GameMode.HARDCORE, selectedMode, hasModeVote);
        boolean randomSelected = Arena.RANDOM_MUSIC_VOTE.equals(selectedTrack);
        ItemStack randomSong = new ItemStack(Items.ENDER_PEARL);
        randomSong.set(DataComponents.CUSTOM_NAME, Component.literal((randomSelected ? "✓ " : "") + "RANDOM SANG")
                .withStyle(randomSelected ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE));
        randomSong.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Stemmer: " + arena.getRandomMusicVoteCount()).withStyle(ChatFormatting.YELLOW),
                Component.literal("La BlockParty trekke en tilfeldig sang").withStyle(ChatFormatting.GRAY),
                Component.literal(randomSelected ? "DITT NÅVÆRENDE VALG" : "Klikk for å stemme eller bytte valg")
                        .withStyle(randomSelected ? ChatFormatting.GREEN : ChatFormatting.LIGHT_PURPLE))));
        songContainer.setItem(4, randomSong);
    }


    private void addModeVote(int slot, net.minecraft.world.item.Item item, String name,
                             Arena.GameMode mode, Arena.GameMode selectedMode, boolean hasModeVote) {
        boolean selected = hasModeVote && selectedMode == mode;
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal((selected ? "✓ " : "") + name)
                .withStyle(selected ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Stemmer: " + arena.getGameModeVoteCount(mode)).withStyle(ChatFormatting.YELLOW),
                Component.literal("Klikk for å stemme").withStyle(ChatFormatting.GRAY))));
        songContainer.setItem(slot, stack);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // Never delegate to ChestMenu: voting icons must not be picked up, moved, or shift-clicked.
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (clickType != ClickType.PICKUP || button != 0) return;
        if (slotId == PREVIOUS_PAGE_SLOT || slotId == NEXT_PAGE_SLOT) {
            List<MusicTrackManager.Track> tracks = MusicTrackManager.getTracks(arena.getId());
            int pageCount = Math.max(1, (tracks.size() + TRACKS_PER_PAGE - 1) / TRACKS_PER_PAGE);
            if (slotId == PREVIOUS_PAGE_SLOT && page > 0) page--;
            if (slotId == NEXT_PAGE_SLOT && page + 1 < pageCount) page++;
            refreshContents();
            broadcastChanges();
            return;
        }
        if (slotId == 47 || slotId == 49 || slotId == 51) {
            Arena.GameMode mode = switch (slotId) {
                case 47 -> Arena.GameMode.BLOCKPARTY;
                case 49 -> Arena.GameMode.MEMORY;
                default -> Arena.GameMode.HARDCORE;
            };
            arena.setPreferredGameMode(serverPlayer, mode);
            refreshContents();
            broadcastChanges();
            return;
        }
        if (slotId == 4) {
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
        // A successful song vote opens the separate game-mode menu from Arena.
    }
}
