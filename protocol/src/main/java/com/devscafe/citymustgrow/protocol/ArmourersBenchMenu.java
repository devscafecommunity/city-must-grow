package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.registries.BuiltInRegistries;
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
 * The armourer's bench's menu (decision forja-e-armas, section 4): a slot for each part of a weapon
 * (head, guard, grip or shaft, pommel) and the weapon they make, which is taken like a crafting
 * result (taking it uses one of each part). What the parts come to (the weapon's numbers, or why
 * they are refused) is worked out on the server by the {@link Bench} behind the menu and comes to
 * the screen as the menu's synced data, so no packet of ours is needed.
 */
public final class ArmourersBenchMenu extends AbstractContainerMenu {

    public static final ResourceKey<MenuType<?>> KEY = ResourceKey.create(Registries.MENU,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "armourers_bench"));
    public static final Identifier PART_ITEM = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "weapon_part");

    /** Part slots, in the order head, guard, grip, pommel; the result's slot index follows them. */
    public static final int PARTS = 4;
    public static final int RESULT = PARTS;
    public static final int PARTS_X = 12;
    public static final int PARTS_Y = 20;
    public static final int PART_STEP = 20;
    public static final int RESULT_X = 148;
    public static final int RESULT_Y = 50;
    public static final int INVENTORY_Y = 118;

    /** Synced data. Refusals are a bit per {@link #REASONS} entry; the numbers are fixed-point. */
    public static final int REFUSALS = 0;
    public static final int DAMAGE_X10 = 1;
    public static final int SPEED_X100 = 2;
    public static final int REACH_X100 = 3;
    public static final int MASS_DAG = 4;
    public static final int LENGTH_CM = 5;
    public static final int BALANCE_X10 = 6;
    public static final int DURABILITY = 7;
    /** How many families the head fits, and which is chosen. */
    public static final int FAMILIES = 8;
    public static final int CHOICE = 9;
    public static final int DATA = 10;

    /** The menu button that turns to the next family the head fits. */
    public static final int NEXT_FAMILY = 0;

    /** Why a combination is refused, in the bit order of {@link #REFUSALS} (the core's reasons, lower case). */
    public static final List<String> REASONS = List.of("unknown_family", "unknown_material", "unknown_quality",
            "unknown_part", "missing_part", "slot_not_in_family", "wrong_slot", "part_not_for_family", "missing_tag",
            "too_light", "too_heavy", "no_damage_kind");

    /** What the parts come to: the weapon (empty when refused), the refusals' bits, the numbers, the families. */
    public record Outcome(ItemStack weapon, int refusals, int damageX10, int speedX100, int reachX100, int massDag,
                          int lengthCm, int balanceX10, int durability, int families) {

        public static final Outcome NOTHING = new Outcome(ItemStack.EMPTY, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    /** The server's side of the bench. */
    public interface Bench {

        /** The client's: it accepts any part anywhere and works nothing out; the server answers. */
        Bench CLIENT = new Bench() {
            @Override
            public int slotOf(ItemStack stack) {
                return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(PART_ITEM) ? -2 : -1;
            }

            @Override
            public Outcome assemble(List<ItemStack> parts, int choice, Player player, long seed) {
                return null;
            }
        };

        /** The part slot (0 to 3) the stack belongs in; -1 if it is no part. */
        int slotOf(ItemStack stack);

        /** What the parts make; null leaves the menu as it is. */
        Outcome assemble(List<ItemStack> parts, int choice, Player player, long seed);

        /** {@code taker} took {@code weapon} off the bench. */
        default void taken(Player taker, ItemStack weapon) {
        }
    }

    private static MenuType<ArmourersBenchMenu> type;

    private final Bench bench;
    private final Player player;
    private final ContainerData data;
    private final SimpleContainer result = new SimpleContainer(1);
    private final SimpleContainer parts = new SimpleContainer(PARTS) {
        @Override
        public void setChanged() {
            super.setChanged();
            slotsChanged(this);
        }
    };
    private long seed;
    private int choice;

    /** The client's side. */
    public ArmourersBenchMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, Bench.CLIENT);
    }

    /** The server's side, over what works the weapon out. */
    public ArmourersBenchMenu(int containerId, Inventory inventory, Bench bench) {
        super(type(), containerId);
        this.bench = Objects.requireNonNull(bench, "bench");
        this.player = inventory.player;
        this.data = new SimpleContainerData(DATA);
        this.seed = inventory.player.getRandom().nextLong();
        for (int part = 0; part < PARTS; part++) {
            int index = part;
            addSlot(new Slot(parts, part, PARTS_X, PARTS_Y + part * PART_STEP) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    int belongs = ArmourersBenchMenu.this.bench.slotOf(stack);
                    return belongs == index || belongs == -2;
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        addSlot(new Slot(result, 0, RESULT_X, RESULT_Y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(Player taker, ItemStack stack) {
                bench.taken(taker, stack);
                assembled();
                super.onTake(taker, stack);
            }
        });
        addStandardInventorySlots(inventory, 8, INVENTORY_Y);
        addDataSlots(data);
    }

    public static void bind(MenuType<ArmourersBenchMenu> registered) {
        type = registered;
    }

    public static MenuType<ArmourersBenchMenu> type() {
        return Objects.requireNonNull(type, "citymustgrow:armourers_bench menu is not registered yet");
    }

    public int data(int index) {
        return data.get(index);
    }

    /** Whether refusal {@code reason} (an index of {@link #REASONS}) stands. */
    public boolean refused(int reason) {
        return (data.get(REFUSALS) & (1 << reason)) != 0;
    }

    public boolean hasWeapon() {
        return !result.getItem(0).isEmpty();
    }

    public boolean hasParts() {
        return !parts.isEmpty();
    }

    /** The parts lying on the bench, one per slot in order. */
    public List<ItemStack> parts() {
        var lying = new ArrayList<ItemStack>();
        for (int part = 0; part < PARTS; part++) {
            lying.add(parts.getItem(part));
        }
        return lying;
    }

    @Override
    public void slotsChanged(Container container) {
        if (container == parts) {
            work();
        }
        super.slotsChanged(container);
    }

    private void work() {
        var outcome = bench.assemble(parts(), choice, player, seed);
        if (outcome == null) {
            return;
        }
        result.setItem(0, outcome.weapon().copy());
        data.set(REFUSALS, outcome.refusals());
        data.set(DAMAGE_X10, outcome.damageX10());
        data.set(SPEED_X100, outcome.speedX100());
        data.set(REACH_X100, outcome.reachX100());
        data.set(MASS_DAG, outcome.massDag());
        data.set(LENGTH_CM, outcome.lengthCm());
        data.set(BALANCE_X10, outcome.balanceX10());
        data.set(DURABILITY, outcome.durability());
        data.set(FAMILIES, outcome.families());
        data.set(CHOICE, outcome.families() == 0 ? 0 : Math.floorMod(choice, outcome.families()));
        broadcastChanges();
    }

    /** The weapon was taken: one of each part went into it, and the next one is another making. */
    private void assembled() {
        for (int part = 0; part < PARTS; part++) {
            parts.removeItemNoUpdate(part);
        }
        seed = player.getRandom().nextLong();
        choice = 0;
        work();
    }

    @Override
    public boolean clickMenuButton(Player clicker, int id) {
        if (id == NEXT_FAMILY) {
            choice++;
            work();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player mover, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        var stack = slot.getItem();
        var before = stack.copy();
        int inventoryFrom = RESULT + 1;
        if (index <= RESULT) {
            if (!moveItemStackTo(stack, inventoryFrom, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, PARTS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == before.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(mover, before);
        return index == RESULT ? ItemStack.EMPTY : before;
    }

    @Override
    public void removed(Player leaver) {
        super.removed(leaver);
        if (bench != Bench.CLIENT) {
            clearContainer(leaver, parts);
        }
    }

    @Override
    public boolean stillValid(Player user) {
        return true;
    }
}
