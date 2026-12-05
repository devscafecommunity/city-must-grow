package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractExchange;
import com.devscafe.citymustgrow.core.contract.ContractMode;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A trade contract (R1.17): a barrel that trades with the market of the village it stands in, on its
 * own, a batch at a time, so funnels can feed and empty it.
 *
 * <p>Slots: the first one is the template (the good the contract trades), then {@link #INPUTS input}
 * slots, then {@link #OUTPUTS output} slots. A {@link ContractMode#BUY} contract takes emeralds in and
 * gives the template good out; a {@link ContractMode#SELL} one takes the template good and gives
 * emeralds. Only plain stacks are accepted (R1.21) and only what the mode pays with, never what it
 * pays out. Hoppers put into the inputs (any side) and take from the outputs; players may use any slot
 * but the outputs for putting things in.
 *
 * <p>Trades happen only while the block is ticking, so in loaded chunks and never as catch-up
 * (R1.20), at the {@link com.devscafe.citymustgrow.core.contract.ContractPacing pace} of the contract
 * and never on a hopper's say (R1.18), each atomically ({@link ContractExchange}, R1.19).
 */
public final class ContractEntity extends BaseContainerBlockEntity implements WorldlyContainer {

    public static final int SIZE = 27;
    public static final int TEMPLATE = 0;
    private static final int[] INPUTS = IntStream.rangeClosed(1, 13).toArray();
    private static final int[] OUTPUTS = IntStream.rangeClosed(14, 26).toArray();
    /** How often a contract that was refused (a copy, over a limit) tries to claim its id again, in ticks. */
    private static final int CLAIM_RETRY = 200;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private UUID id = UUID.randomUUID();
    private UUID owner = new UUID(0, 0);
    private ContractMode mode = ContractMode.BUY;
    private boolean claimed;
    private long nextClaim;
    private ContractBook.Claim claim = ContractBook.Claim.OK;

    public ContractEntity(BlockPos pos, BlockState state) {
        super(ContractBlocks.entityType(), pos, state);
    }

    public UUID contractId() {
        return id;
    }

    public UUID owner() {
        return owner;
    }

    public ContractMode mode() {
        return mode;
    }

    /** Whether the contract is working: its id is registered here (not a copy, not over a limit). */
    public boolean active() {
        return claimed;
    }

    public ContractBook.Claim lastClaim() {
        return claim;
    }

    public void ownedBy(UUID player) {
        owner = player;
        setChanged();
    }

    public ContractMode cycleMode() {
        mode = mode.other();
        setChanged();
        return mode;
    }

    /** Test hook: forget the registration, as after a restart or when the block is placed from data. */
    public void forgetClaim() {
        claimed = false;
        nextClaim = 0;
    }

    // ---- container ----

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> replacement) {
        items = replacement;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.citymustgrow.contract");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return ChestMenu.threeRows(containerId, inventory, this);
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return side == Direction.DOWN ? OUTPUTS : INPUTS;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == TEMPLATE || isInput(slot) && accepts(stack);
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return isInput(slot) && accepts(stack);
    }

    /** Outputs may be taken; so may an input the contract no longer takes (after its mode changed), so nothing is stranded. */
    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot >= OUTPUTS[0] || isInput(slot) && !accepts(stack);
    }

    private static boolean isInput(int slot) {
        return slot >= INPUTS[0] && slot <= INPUTS[INPUTS.length - 1];
    }

    /** R1.21: a plain stack of what the mode pays with. Never the good it pays out, never anything with data (shulkers with contents). */
    boolean accepts(ItemStack stack) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) {
            return false;
        }
        var template = items.get(TEMPLATE);
        return mode == ContractMode.BUY ? stack.is(Items.EMERALD)
                : !template.isEmpty() && stack.is(template.getItem()) && !stack.is(Items.EMERALD);
    }

    // ---- saving ----

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.store("contract_id", UUIDUtil.CODEC, id);
        output.store("owner", UUIDUtil.CODEC, owner);
        output.putString("mode", mode.name());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        input.read("contract_id", UUIDUtil.CODEC).ifPresent(saved -> id = saved);
        input.read("owner", UUIDUtil.CODEC).ifPresent(saved -> owner = saved);
        try {
            mode = ContractMode.valueOf(input.getStringOr("mode", ContractMode.BUY.name()));
        } catch (IllegalArgumentException unknown) {
            mode = ContractMode.BUY;
        }
        claimed = false;
        nextClaim = 0;
    }

    /** The contract's own block is gone: its id and its place under the limits are free, what it holds drops. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel) {
            ContractSavedData.of(serverLevel.getServer()).release(id, site(serverLevel, Optional.empty()));
            Containers.dropContents(serverLevel, pos, this);
        }
        super.preRemoveSideEffects(pos, state);
    }

    // ---- ticking ----

    public static void tick(Level level, BlockPos pos, BlockState state, ContractEntity contract) {
        if (level instanceof ServerLevel serverLevel) {
            contract.serverTick(serverLevel);
        }
    }

    private void serverTick(ServerLevel level) {
        var hub = ContractHub.current();
        if (hub.isEmpty()) {
            return;
        }
        long time = level.getGameTime();
        if (!claimed && (time < nextClaim || !claim(level, hub.get()))) {
            if (!claimed) {
                nextClaim = time + CLAIM_RETRY;
            }
            return;
        }
        if (hub.get().pacing().due(time, Math.floorMod(id.hashCode(), hub.get().pacing().intervalTicks()))) {
            trade(level, hub.get(), time);
        }
    }

    /** Registers the contract's id here; true if it may work. */
    public boolean claim(ServerLevel level, ContractHub hub) {
        var village = hub.markets().nearestVillage(level, worldPosition, Markets.VILLAGER_RANGE).map(Village::id);
        var server = level.getServer();
        claim = ContractSavedData.of(server).claim(id, site(level, village.map(v -> v)), hub.limits(),
                other -> standsElsewhere(server, other));
        claimed = claim.accepted();
        return claimed;
    }

    private ContractBook.Site site(ServerLevel level, Optional<com.devscafe.citymustgrow.core.village.VillageId> village) {
        return new ContractBook.Site(level.dimension().identifier().toString(), SettlementScanner.position(worldPosition),
                owner, village);
    }

    /** Whether the contract with this id really stands at {@code other}; unknown (unloaded) counts as yes: refuse the copy. */
    private boolean standsElsewhere(net.minecraft.server.MinecraftServer server, ContractBook.Site other) {
        var key = ResourceKey.create(Registries.DIMENSION, Identifier.parse(other.dimension()));
        var elsewhere = server.getLevel(key);
        if (elsewhere == null) {
            return false;
        }
        var pos = new BlockPos(other.pos().x(), other.pos().y(), other.pos().z());
        if (!elsewhere.isLoaded(pos)) {
            return true;
        }
        return elsewhere.getBlockEntity(pos) instanceof ContractEntity found && found.id.equals(id) && found != this;
    }

    private void trade(ServerLevel level, ContractHub hub, long time) {
        var template = items.get(TEMPLATE);
        if (template.isEmpty() || template.is(Items.EMERALD)) {
            return;
        }
        var village = hub.markets().nearestVillage(level, worldPosition, Markets.VILLAGER_RANGE);
        if (village.isEmpty()) {
            return;
        }
        long day = time / GameTime.TICKS_PER_DAY;
        var villageId = village.get().id();
        if (!hub.spend(id, owner, villageId, day)) {
            return;
        }
        var good = template.getItem();
        boolean buying = mode == ContractMode.BUY;
        long held = count(buying ? Items.EMERALD : good);
        long room = room(buying ? good : Items.EMERALD);
        var deal = ContractExchange.trade(hub.markets().service(level), village.get(), new TraderId(owner), mode,
                itemId(good), held, room, hub.pacing().lot());
        if (!deal.done()) {
            hub.refund(id, owner, villageId, day);
            return;
        }
        if (buying) {
            take(Items.EMERALD, deal.emeralds());
            give(good, deal.quantity());
        } else {
            take(good, deal.quantity());
            give(Items.EMERALD, deal.emeralds());
        }
        setChanged();
    }

    private static ResourceId itemId(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        return ResourceId.of(key.getNamespace(), key.getPath());
    }

    // ---- stacks ----

    /** Plain units of {@code item} in the input slots. */
    private long count(Item item) {
        long total = 0;
        for (int slot : INPUTS) {
            var stack = items.get(slot);
            if (stack.is(item) && stack.getComponentsPatch().isEmpty()) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** Units of {@code item} the output slots can still take. */
    private long room(Item item) {
        long room = 0;
        for (int slot : OUTPUTS) {
            var stack = items.get(slot);
            if (stack.isEmpty()) {
                room += item.getDefaultMaxStackSize();
            } else if (stack.is(item) && stack.getComponentsPatch().isEmpty()) {
                room += Math.max(0, stack.getMaxStackSize() - stack.getCount());
            }
        }
        return room;
    }

    private void take(Item item, long amount) {
        long left = amount;
        for (int slot : INPUTS) {
            var stack = items.get(slot);
            if (left > 0 && stack.is(item) && stack.getComponentsPatch().isEmpty()) {
                int taken = (int) Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        if (left > 0) {
            throw new IllegalStateException("contract " + id + " took " + (amount - left) + " of " + amount + " " + item);
        }
    }

    private void give(Item item, long amount) {
        long left = amount;
        for (int slot : OUTPUTS) {
            if (left == 0) {
                break;
            }
            var stack = items.get(slot);
            if (stack.isEmpty()) {
                int put = (int) Math.min(left, item.getDefaultMaxStackSize());
                items.set(slot, new ItemStack(item, put));
                left -= put;
            } else if (stack.is(item) && stack.getComponentsPatch().isEmpty()) {
                int put = (int) Math.min(left, Math.max(0, stack.getMaxStackSize() - stack.getCount()));
                stack.grow(put);
                left -= put;
            }
        }
        if (left > 0) {
            throw new IllegalStateException("contract " + id + " could not deliver " + left + " of " + amount + " " + item);
        }
    }
}
