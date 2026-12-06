package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractCatalog;
import com.devscafe.citymustgrow.core.contract.ContractExchange;
import com.devscafe.citymustgrow.core.contract.ContractLease;
import com.devscafe.citymustgrow.core.contract.ContractLevel;
import com.devscafe.citymustgrow.core.contract.ContractMode;
import com.devscafe.citymustgrow.core.contract.ContractPause;
import com.devscafe.citymustgrow.core.contract.ContractTerms;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.ContractMenu;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.component.CustomData;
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
 * slots, then {@link #OUTPUTS output} slots, laid out by {@link ContractMenu}, its own screen (R1.25). A {@link ContractMode#BUY} contract takes emeralds in and
 * gives the template good out; a {@link ContractMode#SELL} one takes the template good and gives
 * emeralds. Only plain stacks are accepted (R1.21) and only what the mode pays with, never what it
 * pays out. Hoppers put into the inputs (any side) and take from the outputs; players may use any slot
 * but the outputs for putting things in.
 *
 * <p>Trades happen only while the block is ticking, so in loaded chunks and never as catch-up
 * (R1.20), at the {@link com.devscafe.citymustgrow.core.contract.ContractPacing pace} of the contract
 * and never on a hopper's say (R1.18), each atomically ({@link ContractExchange}, R1.19).
 *
 * <p>Buying a good villagers make needs a craftsman of its level in the village and a contract that
 * reached that level by trading ({@link ContractCatalog}, R1.23). The lease is paid every week from
 * the emeralds in its slots ({@link ContractLease}, R1.24). Its XP and lease live in the
 * {@link ContractBook} under its id; broken, it is suspended, and its item carries the id
 * ({@value #ID_KEY} in the item's custom data) so placing it again recovers it.
 */
public final class ContractEntity extends BaseContainerBlockEntity implements WorldlyContainer {

    public static final int SIZE = ContractMenu.SIZE;
    public static final int TEMPLATE = ContractMenu.TEMPLATE;
    private static final int[] INPUTS = IntStream.range(ContractMenu.FIRST_INPUT, ContractMenu.FIRST_OUTPUT).toArray();
    private static final int[] OUTPUTS = IntStream.range(ContractMenu.FIRST_OUTPUT, ContractMenu.SIZE).toArray();
    /** How often a contract that was refused (a copy, over a limit) tries to claim its id again, in ticks. */
    private static final int CLAIM_RETRY = 200;
    /** How often an open screen's state is brought up to date, in ticks. */
    private static final int VIEW_REFRESH = 20;
    /** Where the item of a broken contract keeps its id. */
    public static final String ID_KEY = "contract_id";

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private UUID id = UUID.randomUUID();
    private UUID owner = new UUID(0, 0);
    private ContractMode mode = ContractMode.BUY;
    private boolean claimed;
    private long nextClaim;
    private ContractBook.Claim claim = ContractBook.Claim.OK;
    private ContractPause pause = ContractPause.NONE;
    private int viewers;
    private final int[] view = new int[ContractMenu.DATA];
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return view[index];
        }

        @Override
        public void set(int index, int value) {
            view[index] = value;
        }

        @Override
        public int getCount() {
            return ContractMenu.DATA;
        }
    };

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

    /** The level its XP reached (not capped by a craftsman), from the book. */
    public int level(ServerLevel serverLevel) {
        return ContractSavedData.of(serverLevel.getServer()).book().terms(id).level();
    }

    /** Why it did not trade the last time it tried, or {@link ContractPause#NONE}. */
    public ContractPause pause() {
        return pause;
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
        if (level instanceof ServerLevel serverLevel) {
            ContractHub.current().ifPresent(hub -> refresh(serverLevel, hub, serverLevel.getGameTime()));
        }
        return new ContractMenu(containerId, inventory, this, data);
    }

    @Override
    public void startOpen(ContainerUser user) {
        viewers++;
    }

    @Override
    public void stopOpen(ContainerUser user) {
        viewers = Math.max(0, viewers - 1);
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

    /** The item of a broken contract carries its id, so placing it again recovers the contract (R1.24). */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        var tag = new CompoundTag();
        tag.store(ID_KEY, UUIDUtil.CODEC, id);
        components.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        var custom = components.get(DataComponents.CUSTOM_DATA);
        if (custom != null) {
            custom.copyTag().read(ID_KEY, UUIDUtil.CODEC).ifPresent(saved -> {
                id = saved;
                claimed = false;
                nextClaim = 0;
            });
        }
    }

    /**
     * The contract's own block is gone (broken, blown up): it is suspended, out of the limits, and what
     * it holds drops. Its item (if it survived) recovers it.
     */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel) {
            var data = ContractSavedData.of(serverLevel.getServer());
            data.suspend(id, site(serverLevel, Optional.empty()), serverLevel.getGameTime() / GameTime.TICKS_PER_DAY);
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
        } else if (viewers > 0 && time % VIEW_REFRESH == 0) {
            refresh(level, hub.get(), time);
        }
    }

    /** Registers the contract's id here; true if it may work. */
    public boolean claim(ServerLevel level, ContractHub hub) {
        var village = hub.markets().nearestVillage(level, worldPosition, Markets.VILLAGER_RANGE).map(Village::id);
        var server = level.getServer();
        claim = ContractSavedData.of(server).claim(id, site(level, village.map(v -> v)), level.getGameTime() / GameTime.TICKS_PER_DAY,
                hub.limits(), other -> standsElsewhere(server, other));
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

    /** What the contract sees before a trade: why it would not trade, and the numbers its screen shows. */
    private record Outlook(ContractPause pause, Optional<Village> village, ContractCatalog.Gate gate, ContractTerms terms,
                           int dailyTrades, long day) {
    }

    private void trade(ServerLevel level, ContractHub hub, long time) {
        var outlook = look(level, hub, time, true);
        if (outlook.pause() != ContractPause.NONE) {
            settle(level, hub, outlook, outlook.pause());
            return;
        }
        var village = outlook.village().orElseThrow();
        long day = outlook.day();
        var villageId = village.id();
        if (!hub.spend(id, owner, villageId, day, outlook.dailyTrades())) {
            settle(level, hub, outlook, ContractPause.DAILY_LIMIT);
            return;
        }
        var good = items.get(TEMPLATE).getItem();
        boolean buying = mode == ContractMode.BUY;
        long held = count(buying ? Items.EMERALD : good);
        long room = room(buying ? good : Items.EMERALD);
        var deal = ContractExchange.trade(hub.markets().service(level), village, new TraderId(owner), mode,
                itemId(good), held, room, hub.pacing().lot());
        if (!deal.done()) {
            hub.refund(id, owner, villageId, day);
            settle(level, hub, outlook, ContractPause.of(deal.status()));
            return;
        }
        if (buying) {
            take(Items.EMERALD, deal.emeralds());
            give(good, deal.quantity());
        } else {
            take(good, deal.quantity());
            give(Items.EMERALD, deal.emeralds());
        }
        var book = ContractSavedData.of(level.getServer());
        var terms = outlook.terms().withXp(ContractLevel.gain(outlook.terms().xp(), ContractLevel.XP_PER_TRADE, outlook.gate().cap()));
        book.update(id, terms);
        setChanged();
        settle(level, hub, new Outlook(ContractPause.NONE, outlook.village(), outlook.gate(), terms, outlook.dailyTrades(), day),
                ContractPause.NONE);
    }

    /** Brings the screen's numbers up to date without trading (and without paying the rent). */
    private void refresh(ServerLevel level, ContractHub hub, long time) {
        var outlook = look(level, hub, time, false);
        // A market refusal is only known by trying: until the next trade, keep the last one shown.
        var shown = outlook.pause() == ContractPause.NONE && marketRefusal(pause) ? pause : outlook.pause();
        show(level, hub, outlook, shown);
    }

    private static boolean marketRefusal(ContractPause reason) {
        return switch (reason) {
            case VILLAGE_CANNOT_PAY, NOT_TRADED, UNTRUSTED, BUSY, OUT_OF_STOCK -> true;
            default -> false;
        };
    }

    private void settle(ServerLevel level, ContractHub hub, Outlook outlook, ContractPause reason) {
        pause = reason;
        show(level, hub, outlook, reason);
    }

    /**
     * Looks at everything that may stop a trade, in order: the claim, the template, the village, the
     * craftsman and the contract's level (buying only), the lease, the day's trades, the payment, the
     * room and the village's stock. With {@code payRent}, a lease that ran out is renewed from the
     * emeralds in the slots when they are enough.
     */
    private Outlook look(ServerLevel level, ContractHub hub, long time, boolean payRent) {
        long day = time / GameTime.TICKS_PER_DAY;
        var book = ContractSavedData.of(level.getServer());
        var terms = book.book().terms(id);
        var plain = new ContractCatalog.Gate(Optional.empty(), ContractLevel.MIN, ContractLevel.MIN, Optional.empty());
        int base = hub.pacing().dailyTrades();
        if (!claimed) {
            return new Outlook(ContractPause.REFUSED, Optional.empty(), plain, terms, base, day);
        }
        var template = items.get(TEMPLATE);
        if (template.isEmpty() || template.is(Items.EMERALD)) {
            return new Outlook(ContractPause.NO_TEMPLATE, Optional.empty(), plain, terms, base, day);
        }
        var village = hub.markets().nearestVillage(level, worldPosition, Markets.VILLAGER_RANGE);
        if (village.isEmpty()) {
            return new Outlook(ContractPause.NO_VILLAGE, village, plain, terms, base, day);
        }
        var good = template.getItem();
        var gate = mode == ContractMode.BUY
                ? ContractCatalog.VANILLA.gate(itemId(good), terms.xp(), Craftsmen.of(level, village.get()))
                : plain;
        int daily = ContractLevel.dailyTrades(gate.working(), base);
        if (!gate.open()) {
            return new Outlook(ContractPause.of(gate.refusal().orElseThrow()), village, gate, terms, daily, day);
        }
        if (ContractLease.due(terms, day)) {
            long rent = ContractLease.rent(gate.working());
            if (emeralds() < rent) {
                return new Outlook(ContractPause.LEASE, village, gate, terms, daily, day);
            }
            if (payRent) {
                payRent(rent);
                terms = ContractLease.renewed(terms, day);
                book.update(id, terms);
                setChanged();
            }
        }
        if (hub.used(id, day) >= daily || hub.sharedCapsUsed(owner, village.get().id(), day)) {
            return new Outlook(ContractPause.DAILY_LIMIT, village, gate, terms, daily, day);
        }
        boolean buying = mode == ContractMode.BUY;
        if (count(buying ? Items.EMERALD : good) <= 0) {
            return new Outlook(ContractPause.NO_PAYMENT, village, gate, terms, daily, day);
        }
        if (room(buying ? good : Items.EMERALD) <= 0) {
            return new Outlook(ContractPause.OUTPUT_FULL, village, gate, terms, daily, day);
        }
        if (buying && village.get().stockpile().amount(itemId(good)) <= 0) {
            return new Outlook(ContractPause.OUT_OF_STOCK, village, gate, terms, daily, day);
        }
        return new Outlook(ContractPause.NONE, village, gate, terms, daily, day);
    }

    /** Fills the menu data the screen reads. */
    private void show(ServerLevel level, ContractHub hub, Outlook outlook, ContractPause reason) {
        var terms = outlook.terms();
        int working = outlook.gate().working();
        view[ContractMenu.MODE] = mode == ContractMode.SELL ? 1 : 0;
        view[ContractMenu.LEVEL] = working;
        view[ContractMenu.CAP] = outlook.gate().cap();
        view[ContractMenu.TIER] = outlook.gate().entry().isPresent() ? outlook.gate().tier() : 0;
        view[ContractMenu.XP] = small(terms.xp());
        view[ContractMenu.XP_FROM] = small(ContractLevel.threshold(terms.level()));
        view[ContractMenu.XP_TO] = small(ContractLevel.next(terms.level()));
        view[ContractMenu.TRADES] = hub.used(id, outlook.day());
        view[ContractMenu.DAILY] = outlook.dailyTrades();
        view[ContractMenu.PAUSE] = ContractMenu.Pause.valueOf(reason.name()).ordinal();
        var template = items.get(TEMPLATE);
        view[ContractMenu.STOCK] = outlook.village()
                .map(village -> small(template.isEmpty() ? 0 : village.stockpile().amount(itemId(template.getItem()))))
                .orElse(0);
        view[ContractMenu.RENT] = small(ContractLease.rent(working));
        view[ContractMenu.LEASE_DAYS] = small(ContractLease.daysLeft(terms, outlook.day()));
    }

    private static int small(long value) {
        return (int) Math.max(0, Math.min(ContractMenu.MAX_VALUE, value));
    }

    /** Emeralds anywhere in the contract (inputs and outputs), for the rent. */
    private long emeralds() {
        long total = 0;
        for (int slot = ContractMenu.FIRST_INPUT; slot < SIZE; slot++) {
            var stack = items.get(slot);
            if (stack.is(Items.EMERALD) && stack.getComponentsPatch().isEmpty()) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** Takes the rent, the outputs first (what selling earned), then the inputs; the emeralds leave the world. */
    private void payRent(long rent) {
        long left = rent;
        for (int slot = SIZE - 1; slot >= ContractMenu.FIRST_INPUT && left > 0; slot--) {
            var stack = items.get(slot);
            if (stack.is(Items.EMERALD) && stack.getComponentsPatch().isEmpty()) {
                int taken = (int) Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
    }

    /** What the screen and {@code debug contracts} show: the reason it is not trading, with the numbers. */
    public int viewValue(int index) {
        return view[index];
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
