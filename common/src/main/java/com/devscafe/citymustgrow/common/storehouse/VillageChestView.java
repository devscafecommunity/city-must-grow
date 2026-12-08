package com.devscafe.citymustgrow.common.storehouse;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.trade.Goods;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * One player's look into a village's stock through a village chest: a page of {@link
 * VillageChestMenu#SIZE} goods, sorted by id, each slot holding up to a stack of its good.
 *
 * <p>The stock is the only truth. The slots are a picture of it that the menu lets the player
 * change; {@link #sync} turns the difference between the picture and the slots into stock changes
 * (what left the slots was taken, what entered them was given, as far as the stock has room; the
 * rest goes back to the player) and then paints the page again. It runs before and after every
 * click and every tick, so the picture is never stale when it is acted on and nothing is copied.
 *
 * <p>What the player took and did not give back is settled when they close the chest (R4.10):
 * paid for with the emeralds they carry, or theft.
 */
public final class VillageChestView implements Container, VillageChestMenu.Stock {

    /** A chest no village built opens onto the village whose center is this close. */
    public static final int REACH = 96;
    private static final double USE_RANGE = 4.0;

    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer player;
    private final VillageRepository villages;
    private final VillageId village;
    private final String villageName;
    private final NonNullList<ItemStack> slots = NonNullList.withSize(VillageChestMenu.SIZE, ItemStack.EMPTY);
    /** What the page showed when it was last painted: the good and the units of each slot. */
    private final Item[] shownItem = new Item[VillageChestMenu.SIZE];
    private final int[] shownCount = new int[VillageChestMenu.SIZE];
    /** Units the village holds of the good of each slot. */
    private final long[] amounts = new long[VillageChestMenu.SIZE];
    /** What this player gave (positive) and took (negative) since opening the chest, by good. */
    private final TreeMap<ResourceId, Long> session = new TreeMap<>();
    /** The goods the search lets through; null for all. */
    private Set<Item> matching;
    private int page;
    private int pages = 1;
    private int goods;
    private long capacity;
    private boolean gone;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case VillageChestMenu.PAGE -> page;
                case VillageChestMenu.PAGES -> pages;
                case VillageChestMenu.GOODS -> Math.min(goods, Short.MAX_VALUE);
                case VillageChestMenu.CAPACITY -> VillageChestMenu.low(capacity);
                case VillageChestMenu.CAPACITY + 1 -> VillageChestMenu.high(capacity);
                default -> {
                    int slot = (index - VillageChestMenu.FIRST_AMOUNT) / 2;
                    if (index < VillageChestMenu.FIRST_AMOUNT || slot >= VillageChestMenu.SIZE) {
                        yield 0;
                    }
                    yield (index - VillageChestMenu.FIRST_AMOUNT) % 2 == 0 ? VillageChestMenu.low(amounts[slot])
                            : VillageChestMenu.high(amounts[slot]);
                }
            };
        }

        @Override
        public void set(int index, int value) {
            // The server decides; the client only reads.
        }

        @Override
        public int getCount() {
            return VillageChestMenu.DATA;
        }
    };

    private VillageChestView(ServerLevel level, BlockPos pos, ServerPlayer player, VillageRepository villages, Village village) {
        this.level = level;
        this.pos = pos;
        this.player = player;
        this.villages = villages;
        this.village = village.id();
        this.villageName = village.name();
        sync();
    }

    /**
     * The stock the chest at {@code pos} opens for {@code player}: that of the village that built
     * it, else of the nearest village within {@link #REACH}; empty with no village there.
     */
    public static Optional<VillageChestView> open(ServerLevel level, BlockPos pos, ServerPlayer player) {
        VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        return villageOf(villages, pos).map(village -> new VillageChestView(level, pos, player, villages, village));
    }

    /** The village a chest at {@code pos} belongs to. */
    public static Optional<Village> villageOf(VillageRepository villages, BlockPos pos) {
        var here = SettlementScanner.position(pos);
        return villages.all().stream()
                .filter(village -> village.storehouse().map(storehouse -> storehouse.chest().equals(here)).orElse(false))
                .findFirst()
                .or(() -> villages.all().stream()
                        .filter(village -> village.site().center().horizontalDistanceSquared(here) <= (long) REACH * REACH)
                        .min(Comparator.comparingLong(village -> village.site().center().horizontalDistanceSquared(here))));
    }

    public String villageName() {
        return villageName;
    }

    public ContainerData data() {
        return data;
    }

    // --- the stock behind the menu ---

    @Override
    public void sync() {
        var found = villages.find(village);
        if (found.isEmpty()) {
            // The village is gone: nothing here was ever the player's to keep.
            gone = true;
            forget();
            return;
        }
        boolean changed = settle(found.get().stockpile());
        paint(found.get());
        if (changed) {
            villages.save(found.get());
        }
    }

    @Override
    public void turn(int by) {
        page += by;
        sync();
    }

    @Override
    public void search(Optional<Collection<Item>> wanted) {
        matching = wanted.<Set<Item>>map(LinkedHashSet::new).orElse(null);
        page = 0;
        sync();
    }

    @Override
    public int give(ItemStack stack, int count) {
        var found = villages.find(village);
        if (found.isEmpty() || !VillageChestMenu.plain(stack) || count <= 0) {
            return 0;
        }
        var good = Goods.id(stack.getItem());
        int stored = (int) found.get().stockpile().store(good, Math.min(count, stack.getCount()));
        if (stored > 0) {
            session.merge(good, (long) stored, Long::sum);
            villages.save(found.get());
        }
        return stored;
    }

    @Override
    public void closed() {
        var taken = new TreeMap<ResourceId, Long>();
        session.forEach((good, change) -> {
            if (change < 0) {
                taken.put(good, -change);
            }
        });
        session.clear();
        if (taken.isEmpty()) {
            return;
        }
        villages.find(village).ifPresent(found -> CityMustGrow.running()
                .ifPresent(mod -> mod.markets().taken(level, found, player.getUUID(), taken)));
    }

    /** What the slots hold beyond (or short of) what the page showed goes to (or leaves) the stock. */
    private boolean settle(Stockpile stock) {
        var changes = new TreeMap<ResourceId, Long>();
        for (int slot = 0; slot < VillageChestMenu.SIZE; slot++) {
            if (shownCount[slot] > 0) {
                changes.merge(Goods.id(shownItem[slot]), (long) -shownCount[slot], Long::sum);
            }
            var stack = slots.get(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (VillageChestMenu.plain(stack)) {
                changes.merge(Goods.id(stack.getItem()), (long) stack.getCount(), Long::sum);
            } else {
                // Never the village's: back to whoever holds the chest open.
                player.getInventory().placeItemBackInInventory(stack.copy());
                slots.set(slot, ItemStack.EMPTY);
            }
        }
        boolean changed = false;
        for (var change : changes.entrySet()) {
            var good = change.getKey();
            long units = change.getValue();
            if (units < 0) {
                long taken = stock.withdrawUpTo(good, -units);
                session.merge(good, -taken, Long::sum);
                changed |= taken > 0;
            } else if (units > 0) {
                long stored = stock.store(good, units);
                session.merge(good, stored, Long::sum);
                changed |= stored > 0;
                handBack(good, units - stored);
            }
        }
        return changed;
    }

    /** What the stock had no room for returns to the player (dropped at their feet if they have none either). */
    private void handBack(ResourceId good, long units) {
        var item = Goods.item(good);
        long left = units;
        while (left > 0 && item.isPresent()) {
            int count = (int) Math.min(left, item.get().getDefaultMaxStackSize());
            player.getInventory().placeItemBackInInventory(new ItemStack(item.get(), count));
            left -= count;
        }
    }

    /** The slots show the stock's page as it is now. */
    private void paint(Village found) {
        var held = new ArrayList<Map.Entry<Item, Long>>();
        found.stockpile().snapshot().forEach((good, amount) -> Goods.item(good)
                .filter(item -> matching == null || matching.contains(item))
                .ifPresent(item -> held.add(Map.entry(item, amount))));
        goods = held.size();
        pages = Math.max(1, (goods + VillageChestMenu.SIZE - 1) / VillageChestMenu.SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        long limit = Storage.capacity(found);
        capacity = limit == Stockpile.UNLIMITED ? 0 : limit;
        for (int slot = 0; slot < VillageChestMenu.SIZE; slot++) {
            int index = page * VillageChestMenu.SIZE + slot;
            if (index >= held.size()) {
                show(slot, null, 0, 0);
                continue;
            }
            var good = held.get(index);
            show(slot, good.getKey(), (int) Math.min(good.getValue(), good.getKey().getDefaultMaxStackSize()), good.getValue());
        }
    }

    private void show(int slot, Item item, int count, long amount) {
        slots.set(slot, count > 0 ? new ItemStack(item, count) : ItemStack.EMPTY);
        shownItem[slot] = count > 0 ? item : null;
        shownCount[slot] = count;
        amounts[slot] = amount;
    }

    /** Empties the picture without anything counting as taken. */
    private void forget() {
        for (int slot = 0; slot < VillageChestMenu.SIZE; slot++) {
            show(slot, null, 0, 0);
        }
    }

    // --- the page as a container, for the menu's slots ---

    @Override
    public int getContainerSize() {
        return VillageChestMenu.SIZE;
    }

    @Override
    public boolean isEmpty() {
        return slots.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return slots.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return ContainerHelper.removeItem(slots, slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(slots, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        slots.set(slot, stack);
    }

    @Override
    public void setChanged() {
        // Changes reach the stock at the next sync, right after the click that made them.
    }

    @Override
    public boolean stillValid(Player user) {
        return !gone && level.getBlockState(pos).is(VillageChestBlocks.block())
                && user.isWithinBlockInteractionRange(pos, USE_RANGE);
    }

    /** A plain good the village still has room for. */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return VillageChestMenu.plain(stack) && villages.find(village)
                .map(found -> found.stockpile().room(Goods.id(stack.getItem())) > 0)
                .orElse(false);
    }

    @Override
    public void clearContent() {
        forget();
    }
}
