package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The village chest's menu: one page of the village's stock over the player's inventory. Each of
 * its {@link #SIZE} slots shows one good, up to a stack of it; how much the village really holds
 * comes with the menu's synced data ({@link #amount}), as do the page, the pages and the capacity.
 * The server keeps the page in line with the stock ({@link Stock}) before and after every click, so
 * taking and giving change the stock itself and nothing is ever copied; the screen only shows it.
 * Part of the wire contract: changing the slots or the data bumps {@link ProtocolVersion}.
 */
public final class VillageChestMenu extends AbstractContainerMenu {

    public static final ResourceKey<MenuType<?>> KEY = ResourceKey.create(Registries.MENU,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "village_chest"));

    public static final int COLUMNS = 9;
    public static final int ROWS = 6;
    /** Goods on a page. */
    public static final int SIZE = COLUMNS * ROWS;
    public static final int GRID_X = 8;
    public static final int GRID_Y = 18;
    public static final int INVENTORY_Y = 139;

    /** Synced data: the page shown (from 0) and how many there are (at least 1). */
    public static final int PAGE = 0;
    public static final int PAGES = 1;
    /** How many goods the stock holds (of those the search lets through). */
    public static final int GOODS = 2;
    /** Units of each good the stock has room for, in two halves ({@link #join}); 0 if it has no limit. */
    public static final int CAPACITY = 3;
    /** Units of the good of each slot the village holds, in two halves each. */
    public static final int FIRST_AMOUNT = 5;
    public static final int DATA = FIRST_AMOUNT + 2 * SIZE;
    /** Vanilla sends menu data as shorts: a number goes as two halves of this many bits. */
    private static final int HALF_BITS = 15;
    private static final int HALF_MASK = (1 << HALF_BITS) - 1;
    /** The largest number two halves carry. */
    public static final int MAX_VALUE = (1 << (2 * HALF_BITS)) - 1;

    /** Menu buttons ({@link #clickMenuButton}). */
    public static final int PREVIOUS_PAGE = 0;
    public static final int NEXT_PAGE = 1;

    /** The stock behind the menu, on the server. */
    public interface Stock {

        /** The client's side: it only predicts, the server answers. */
        Stock NONE = new Stock() {
            @Override
            public void sync() {
            }

            @Override
            public void turn(int pages) {
            }

            @Override
            public void search(Optional<Collection<Item>> matching) {
            }

            @Override
            public int give(ItemStack stack, int count) {
                return count;
            }

            @Override
            public void closed() {
            }
        };

        /** What changed in the slots goes to the stock, then the slots show the stock's page again. */
        void sync();

        void turn(int pages);

        /** Shows only these goods; all of them when empty. */
        void search(Optional<Collection<Item>> matching);

        /** Puts up to {@code count} of {@code stack}'s good straight in the stock; returns what went in. */
        int give(ItemStack stack, int count);

        void closed();
    }

    private static MenuType<VillageChestMenu> type;

    private final Container container;
    private final ContainerData data;
    private final Stock stock;

    /** The client's side: empty slots and data, filled by the server. */
    public VillageChestMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(SIZE), new SimpleContainerData(DATA), Stock.NONE);
    }

    /** The server's side, over a page of the village's stock. */
    public VillageChestMenu(int containerId, Inventory inventory, Container container, ContainerData data, Stock stock) {
        super(type(), containerId);
        checkContainerSize(container, SIZE);
        checkContainerDataCount(data, DATA);
        this.container = container;
        this.data = data;
        this.stock = Objects.requireNonNull(stock, "stock");
        container.startOpen(inventory.player);
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                addSlot(new Good(container, row * COLUMNS + column, GRID_X + column * 18, GRID_Y + row * 18));
            }
        }
        addStandardInventorySlots(inventory, 8, INVENTORY_Y);
        addDataSlots(data);
    }

    /**
     * Each loader builds the menu type from {@code VillageChestMenu::new}, registers it under
     * {@link #KEY} and binds it here.
     */
    public static void bind(MenuType<VillageChestMenu> registered) {
        type = registered;
    }

    public static MenuType<VillageChestMenu> type() {
        return Objects.requireNonNull(type, "citymustgrow:village_chest menu is not registered yet");
    }

    /** The lower half of {@code value} as menu data. */
    public static int low(long value) {
        return (int) (Math.min(Math.max(0, value), MAX_VALUE) & HALF_MASK);
    }

    /** The upper half of {@code value} as menu data. */
    public static int high(long value) {
        return (int) (Math.min(Math.max(0, value), MAX_VALUE) >> HALF_BITS);
    }

    public static int join(int low, int high) {
        return ((high & HALF_MASK) << HALF_BITS) | (low & HALF_MASK);
    }

    public int page() {
        return data.get(PAGE);
    }

    public int pages() {
        return Math.max(1, data.get(PAGES));
    }

    public int goods() {
        return data.get(GOODS);
    }

    /** Units of each good the stock has room for; 0 if it has no limit. */
    public int capacity() {
        return join(data.get(CAPACITY), data.get(CAPACITY + 1));
    }

    /** Units the village holds of the good in stock slot {@code slot}. */
    public int amount(int slot) {
        return slot < 0 || slot >= SIZE ? 0 : join(data.get(FIRST_AMOUNT + 2 * slot), data.get(FIRST_AMOUNT + 2 * slot + 1));
    }

    /** Whether {@code slot} is one of the stock's (not the player's). */
    public boolean isStock(Slot slot) {
        return slot.container == container;
    }

    /** The server's side: the search box changed. */
    public void search(Optional<Collection<Item>> matching) {
        stock.search(matching);
    }

    /** Village goods are plain items: a stack with data of its own (named, enchanted, worn) stays the player's. */
    public static boolean plain(ItemStack stack) {
        return !stack.isEmpty() && stack.getComponentsPatch().isEmpty();
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    /** The stock may have changed since the page was shown: it is brought in line every tick. */
    @Override
    public void broadcastChanges() {
        stock.sync();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != PREVIOUS_PAGE && id != NEXT_PAGE) {
            return false;
        }
        stock.turn(id == NEXT_PAGE ? 1 : -1);
        return true;
    }

    /**
     * The click acts on the stock as it is now, and what it changed goes to the stock at once. A
     * click with a good on the slot of the same good gives it to the village whatever the slot
     * shows (the slot holds a stack at most, the stock far more).
     */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        stock.sync();
        if (clickType == ClickType.PICKUP && (button == 0 || button == 1) && slotId >= 0 && slotId < SIZE) {
            var carried = getCarried();
            var slot = slots.get(slotId);
            if (plain(carried) && slot.hasItem() && ItemStack.isSameItemSameComponents(carried, slot.getItem())) {
                carried.shrink(stock.give(carried, button == 1 ? 1 : carried.getCount()));
                stock.sync();
                return;
            }
        }
        super.clicked(slotId, button, clickType, player);
        stock.sync();
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
        stock.closed();
    }

    /** A double click gathers from the player's own slots only, never a stack out of the stock. */
    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !isStock(slot) && super.canTakeItemForPickAll(stack, slot);
    }

    /** Dragging spreads over the player's own slots only. */
    @Override
    public boolean canDragTo(Slot slot) {
        return !isStock(slot);
    }

    /** Shift-click: a stack from the stock to the inventory; from the inventory straight into the stock. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        var stack = slot.getItem();
        if (index >= SIZE) {
            if (plain(stack)) {
                stack.shrink(stock.give(stack, stack.getCount()));
                if (stack.isEmpty()) {
                    slot.setByPlayer(ItemStack.EMPTY);
                } else {
                    slot.setChanged();
                }
            }
            // Nothing to repeat: what the stock had no room for stays where it was.
            return ItemStack.EMPTY;
        }
        var before = stack.copy();
        if (!moveItemStackTo(stack, SIZE, slots.size(), true)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    /** A slot of the stock: it takes plain goods the village has room for. */
    private static final class Good extends Slot {

        Good(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return plain(stack) && container.canPlaceItem(getContainerSlot(), stack);
        }
    }
}
