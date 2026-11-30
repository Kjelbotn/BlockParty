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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class AchievementMenu extends ChestMenu {
    private static final int ROWS = 5;
    private static final int PAGE_SIZE = 41;
    private static final int TITLE_SLOT = 4;
    private static final int BACK_SLOT = 36;
    private static final int PREVIOUS_PAGE_SLOT = 40;
    private static final int NEXT_PAGE_SLOT = 44;

    private final SimpleContainer contents;
    private final ServerPlayer viewer;
    private AchievementManager.Category category;
    private boolean root;
    private int page;
    private final Map<Integer, AchievementManager.Category> categorySlots = new HashMap<>();

    AchievementMenu(int id, Inventory inv, ServerPlayer viewer) {
        this(id, inv, viewer, null, true, 0, new SimpleContainer(ROWS * 9));
    }

    private AchievementMenu(int id, Inventory inv, ServerPlayer viewer,
                            AchievementManager.Category category, boolean root, int page,
                            SimpleContainer contents) {
        super(MenuType.GENERIC_9x5, id, inv, contents, ROWS);
        this.contents = contents;
        this.viewer = viewer;
        this.category = category;
        this.root = root;
        this.page = Math.max(0, page);
        render();
    }

    private ItemStack named(net.minecraft.world.item.Item item, String name,
                            ChatFormatting color, List<Component> lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME,
                Component.literal(name).withStyle(color, ChatFormatting.BOLD));
        if (!lore.isEmpty()) {
            stack.set(DataComponents.LORE, new ItemLore(lore));
        }
        return stack;
    }

    /**
     * The menu always remains a 9x5 container. All navigation is rendered into
     * this same container instead of opening a replacement menu, so the client
     * screen (and mouse position) is not reset during category/page changes.
     */
    private void render() {
        contents.clearContent();
        categorySlots.clear();

        if (root) {
            contents.setItem(11, named(Items.LIME_CONCRETE, "Fullført", ChatFormatting.GREEN,
                    List.of(Component.literal(AchievementManager.count(viewer,
                            AchievementManager.Category.COMPLETED) + " achievements")
                            .withStyle(ChatFormatting.GRAY))));
            contents.setItem(22, named(Items.ORANGE_CONCRETE, "Pågående", ChatFormatting.GOLD,
                    List.of(Component.literal(AchievementManager.count(viewer,
                            AchievementManager.Category.IN_PROGRESS) + " achievements")
                            .withStyle(ChatFormatting.GRAY))));
            contents.setItem(33, named(Items.RED_CONCRETE, "Ikke påbegynt", ChatFormatting.RED,
                    List.of(Component.literal(AchievementManager.count(viewer,
                            AchievementManager.Category.LOCKED) + " achievements")
                            .withStyle(ChatFormatting.GRAY))));
            contents.setItem(TITLE_SLOT, named(Items.ENCHANTED_BOOK, "ACHIEVEMENTS",
                    ChatFormatting.YELLOW,
                    List.of(Component.literal("Dine prestasjoner i BlockParty")
                            .withStyle(ChatFormatting.GRAY))));

            categorySlots.put(11, AchievementManager.Category.COMPLETED);
            categorySlots.put(22, AchievementManager.Category.IN_PROGRESS);
            categorySlots.put(33, AchievementManager.Category.LOCKED);
            return;
        }

        List<AchievementManager.Entry> entries = AchievementManager.entries(viewer, category);
        int[] achievementSlots = new int[PAGE_SIZE];
        int index = 0;
        for (int slot = 0; slot < ROWS * 9; slot++) {
            if (slot == TITLE_SLOT || slot == BACK_SLOT
                    || slot == PREVIOUS_PAGE_SLOT || slot == NEXT_PAGE_SLOT) {
                continue;
            }
            achievementSlots[index++] = slot;
        }

        int start = page * PAGE_SIZE;
        ChatFormatting color = category == AchievementManager.Category.COMPLETED
                ? ChatFormatting.GREEN
                : category == AchievementManager.Category.IN_PROGRESS
                ? ChatFormatting.GOLD : ChatFormatting.RED;
        net.minecraft.world.item.Item icon = category == AchievementManager.Category.COMPLETED
                ? Items.LIME_CONCRETE
                : category == AchievementManager.Category.IN_PROGRESS
                ? Items.ORANGE_CONCRETE : Items.RED_CONCRETE;

        for (int offset = 0; offset < PAGE_SIZE && start + offset < entries.size(); offset++) {
            AchievementManager.Entry entry = entries.get(start + offset);
            AchievementManager.Achievement achievement = entry.achievement();

            List<Component> lore = new ArrayList<>();
            lore.add(Component.literal(achievement.description()).withStyle(ChatFormatting.GRAY));
            if (category == AchievementManager.Category.COMPLETED) {
                lore.add(Component.literal("Fullført: "
                        + AchievementManager.completedAt(entry.completedAt()))
                        .withStyle(ChatFormatting.GREEN));
            } else if (category == AchievementManager.Category.IN_PROGRESS) {
                lore.add(Component.literal("Fremgang: " + entry.progress() + "/"
                        + achievement.target()).withStyle(ChatFormatting.YELLOW));
                lore.add(Component.literal("Gjenstår: "
                        + Math.max(0, achievement.target() - entry.progress()))
                        .withStyle(ChatFormatting.GRAY));
            } else {
                lore.add(Component.literal("Ikke påbegynt ennå").withStyle(ChatFormatting.GRAY));
            }

            contents.setItem(achievementSlots[offset],
                    named(icon, achievement.title(), color, lore));
        }

        contents.setItem(BACK_SLOT, named(Items.ARROW, "Tilbake", ChatFormatting.YELLOW, List.of()));
        if (page > 0) {
            contents.setItem(PREVIOUS_PAGE_SLOT,
                    named(Items.ARROW, "Forrige side", ChatFormatting.YELLOW, List.of()));
        }
        if (start + PAGE_SIZE < entries.size()) {
            contents.setItem(NEXT_PAGE_SLOT,
                    named(Items.ARROW, "Neste side", ChatFormatting.YELLOW, List.of()));
        }
        contents.setItem(TITLE_SLOT, named(Items.BOOK, "ACHIEVEMENTS", ChatFormatting.YELLOW,
                List.of(Component.literal(entries.size() + " totalt • Side " + (page + 1))
                        .withStyle(ChatFormatting.GRAY))));
    }

    private void refreshInPlace() {
        render();
        broadcastChanges();
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)
                || serverPlayer != viewer
                || type != ClickType.PICKUP
                || button != 0) {
            return;
        }

        if (root) {
            AchievementManager.Category selected = categorySlots.get(slot);
            if (selected != null) {
                category = selected;
                root = false;
                page = 0;
                refreshInPlace();
            }
            return;
        }

        if (slot == BACK_SLOT) {
            root = true;
            category = null;
            page = 0;
            refreshInPlace();
        } else if (slot == PREVIOUS_PAGE_SLOT && page > 0) {
            page--;
            refreshInPlace();
        } else if (slot == NEXT_PAGE_SLOT
                && (page + 1) * PAGE_SIZE < AchievementManager.entries(viewer, category).size()) {
            page++;
            refreshInPlace();
        }
    }
}
