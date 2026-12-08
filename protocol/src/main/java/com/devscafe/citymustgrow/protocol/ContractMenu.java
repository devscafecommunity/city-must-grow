package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Locale;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The contract's own menu (R1.25): the template slot in the middle, the inputs on the left half and
 * the outputs on the right, over the player's inventory. The server fills it from the contract block
 * and sends its state as the menu's synced data ({@link #MODE} to {@link #LEASE_DAYS}); the screen
 * only shows it. Part of the wire contract: changing the slots or the data bumps {@link ProtocolVersion}.
 */
public final class ContractMenu extends AbstractContainerMenu {

    public static final ResourceKey<MenuType<?>> KEY = ResourceKey.create(Registries.MENU,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "contract"));

    public static final int TEMPLATE = 0;
    public static final int FIRST_INPUT = 1;
    public static final int INPUTS = 12;
    public static final int FIRST_OUTPUT = FIRST_INPUT + INPUTS;
    public static final int OUTPUTS = 12;
    public static final int SIZE = FIRST_OUTPUT + OUTPUTS;

    /** Synced data: 0 buying, 1 selling. */
    public static final int MODE = 0;
    /** The level the contract works at. */
    public static final int LEVEL = 1;
    /** The level of the best craftsman of its good (how far it can grow); 0 with none. */
    public static final int CAP = 2;
    /** The level its good needs; 0 for a plain good (no craftsman makes it, or the contract sells). */
    public static final int TIER = 3;
    public static final int XP = 4;
    /** XP at which its level starts. */
    public static final int XP_FROM = 5;
    /** XP at which the next level starts (the same as {@link #XP_FROM} at the top). */
    public static final int XP_TO = 6;
    /** Trades made today, and the most it may make today. */
    public static final int TRADES = 7;
    public static final int DAILY = 8;
    /** The {@link Pause} ordinal. */
    public static final int PAUSE = 9;
    /** Units of its good in the village's stock (capped to what the menu can carry). */
    public static final int STOCK = 10;
    /** Emeralds the next week costs, and the days left on this one. */
    public static final int RENT = 11;
    public static final int LEASE_DAYS = 12;
    public static final int DATA = 13;
    /** Largest value the menu data carries (vanilla sends it as a short). */
    public static final int MAX_VALUE = Short.MAX_VALUE;

    /** Columns and rows of each half. */
    public static final int COLUMNS = 3;
    public static final int ROWS = 4;
    public static final int INPUT_X = 8;
    public static final int OUTPUT_X = 116;
    public static final int GRID_Y = 18;
    public static final int TEMPLATE_X = 80;
    public static final int TEMPLATE_Y = 27;
    public static final int INVENTORY_Y = 139;

    /** Why the contract is not trading; the names match the server's reasons, the screen shows them. */
    public enum Pause {
        NONE, NO_TEMPLATE, NO_VILLAGE, REFUSED, LEASE, NO_CRAFTSMAN, LEVEL_TOO_LOW, DAILY_LIMIT, NO_PAYMENT,
        OUTPUT_FULL, OUT_OF_STOCK, VILLAGE_CANNOT_PAY, NOT_TRADED, UNTRUSTED, BUSY, VILLAGE_FULL;

        public static Pause of(int ordinal) {
            var all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : NONE;
        }

        public String key() {
            return "citymustgrow.contract.pause." + name().toLowerCase(Locale.ROOT);
        }
    }

    private static MenuType<ContractMenu> type;

    private final Container container;
    private final ContainerData data;

    /** The client's side: empty slots and data, filled by the server. */
    public ContractMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(SIZE), new SimpleContainerData(DATA));
    }

    /** The server's side, over the contract block itself. */
    public ContractMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(type(), containerId);
        checkContainerSize(container, SIZE);
        checkContainerDataCount(data, DATA);
        this.container = container;
        this.data = data;
        container.startOpen(inventory.player);
        addSlot(new Slot(container, TEMPLATE, TEMPLATE_X, TEMPLATE_Y));
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int offset = row * COLUMNS + column;
                addSlot(new Input(container, FIRST_INPUT + offset, INPUT_X + column * 18, GRID_Y + row * 18));
            }
        }
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int offset = row * COLUMNS + column;
                addSlot(new Output(container, FIRST_OUTPUT + offset, OUTPUT_X + column * 18, GRID_Y + row * 18));
            }
        }
        addStandardInventorySlots(inventory, 8, INVENTORY_Y);
        addDataSlots(data);
    }

    /**
     * Each loader builds the menu type from {@code ContractMenu::new} (vanilla keeps the constructor
     * private; both loaders open it), registers it under {@link #KEY} and binds it here.
     */
    public static void bind(MenuType<ContractMenu> registered) {
        type = registered;
    }

    public static MenuType<ContractMenu> type() {
        return Objects.requireNonNull(type, "citymustgrow:contract menu is not registered yet");
    }

    public int get(int index) {
        return data.get(index);
    }

    public Pause pause() {
        return Pause.of(data.get(PAUSE));
    }

    public boolean selling() {
        return data.get(MODE) == 1;
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    /** Shift-click: from the contract to the inventory; from the inventory into the inputs only. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        var stack = slot.getItem();
        var before = stack.copy();
        boolean moved = index < SIZE
                ? moveItemStackTo(stack, SIZE, slots.size(), true)
                : moveItemStackTo(stack, FIRST_INPUT, FIRST_OUTPUT, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    /** An input takes only what the contract accepts as payment. */
    private static final class Input extends Slot {

        Input(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return container.canPlaceItem(getContainerSlot(), stack);
        }
    }

    /** Nothing is put into an output: it only holds what the contract hands out. */
    private static final class Output extends Slot {

        Output(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
