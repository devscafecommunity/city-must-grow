package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A companion's gear (decision mestre-da-caravana §4): their two hands and four pieces of armour
 * over the player's inventory, swapped as in a chest. The server's container is the party's store of
 * that companion's gear, so what is put in is theirs to wear and what is taken out comes back whole;
 * an empty slot leaves the troop's own kit on them (never taken out: no free iron). Armour goes only
 * where it is worn. The synced data says which member of the party view it is ({@link #MEMBER}), for
 * the figure. Part of the wire contract: changing the slots or the data bumps {@link ProtocolVersion}.
 */
public final class CompanionGearMenu extends AbstractContainerMenu {

    public static final ResourceKey<MenuType<?>> KEY = ResourceKey.create(Registries.MENU,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "companion_gear"));

    /** The gear's slots, in {@link Gear.Slot}'s order. */
    public static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    public static final int SIZE = 6;
    /** Where each gear slot sits in the window: the armour down the left, the hands by the figure. */
    static final int[][] AT = {{116, 44}, {116, 62}, {8, 8}, {8, 26}, {8, 44}, {8, 62}};
    public static final int INVENTORY_Y = 96;
    /** Synced data: the index of the companion in the party view the client last had. */
    public static final int MEMBER = 0;
    public static final int DATA = 1;
    private static final int PLAYER_SLOTS = 36;

    private static MenuType<CompanionGearMenu> type;

    private final Container gear;
    private final ContainerData data;
    private final Predicate<Player> valid;

    /** The client's side: an empty stand-in, filled by what the server sends. */
    public CompanionGearMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(SIZE), new SimpleContainerData(DATA), player -> true);
    }

    /** The server's side, over the companion's stored {@code gear}; open while {@code valid} holds. */
    public CompanionGearMenu(int containerId, Inventory inventory, Container gear, ContainerData data, Predicate<Player> valid) {
        super(type(), containerId);
        checkContainerSize(gear, SIZE);
        checkContainerDataCount(data, DATA);
        this.gear = gear;
        this.data = data;
        this.valid = Objects.requireNonNull(valid, "valid");
        for (int i = 0; i < SIZE; i++) {
            addSlot(new Worn(gear, i, AT[i][0], AT[i][1], WORN.get(i)));
        }
        addStandardInventorySlots(inventory, 8, INVENTORY_Y);
        addDataSlots(data);
    }

    /** Each loader builds the menu type from {@code CompanionGearMenu::new}, registers it under {@link #KEY} and binds it here. */
    public static void bind(MenuType<CompanionGearMenu> registered) {
        type = registered;
    }

    public static MenuType<CompanionGearMenu> type() {
        return Objects.requireNonNull(type, "citymustgrow:companion_gear menu is not registered yet");
    }

    /** Which member of the party view this is. */
    public int member() {
        return data.get(MEMBER);
    }

    /** What is in the gear slot of {@code slot} ({@link Gear.Slot}'s order). */
    public ItemStack worn(int slot) {
        return gear.getItem(slot);
    }

    /** Whether {@code stack} may be worn in {@code slot}: armour only where it goes, anything in the hands. */
    public static boolean fits(ItemStack stack, EquipmentSlot slot) {
        if (slot.getType() == EquipmentSlot.Type.HAND) {
            return true;
        }
        var equippable = stack.get(DataComponents.EQUIPPABLE);
        return equippable != null && equippable.slot() == slot;
    }

    @Override
    public boolean stillValid(Player player) {
        return valid.test(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        var stack = slot.getItem();
        var before = stack.copy();
        boolean moved = index < SIZE ? moveItemStackTo(stack, SIZE, SIZE + PLAYER_SLOTS, true) : wear(stack);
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

    /** Puts one of {@code stack} in the first empty gear slot it fits: armour where it is worn, else a free hand. */
    private boolean wear(ItemStack stack) {
        for (boolean hands : new boolean[] {false, true}) {
            for (int i = 0; i < SIZE; i++) {
                var slot = slots.get(i);
                if ((WORN.get(i).getType() == EquipmentSlot.Type.HAND) == hands && !slot.hasItem() && slot.mayPlace(stack)) {
                    slot.setByPlayer(stack.split(1));
                    return true;
                }
            }
        }
        return false;
    }

    /** A gear slot: one item, and armour only where it is worn. */
    private static final class Worn extends Slot {

        private final EquipmentSlot worn;

        Worn(Container container, int index, int x, int y, EquipmentSlot worn) {
            super(container, index, x, y);
            this.worn = worn;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return fits(stack, worn);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
