package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.contract.ContractBlocks;
import com.devscafe.citymustgrow.common.contract.ContractEntity;
import com.devscafe.citymustgrow.common.contract.ContractHub;
import com.devscafe.citymustgrow.common.contract.ContractSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractMode;
import com.devscafe.citymustgrow.core.contract.ContractPacing;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.ContractMenu;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.util.ProblemReporter;

/**
 * Trade contracts in the world (R1.26): funnels feeding and emptying them, contracts chained one into
 * another, a contract that cannot deliver, one broken with goods inside, a copy of one, and the limits.
 * Every test checks that goods and emeralds are conserved: what the contracts and funnels hold plus
 * what the village holds is what there was.
 */
final class ContractGameTests {

    private static final ResourceId GOLD = ResourceId.parse("gold_ingot");
    private static final ResourceId EMERALD = ResourceId.parse("emerald");
    /** The village is centred where the contracts stand: tests are placed close together, and a contract trades with the nearest village. */
    private static final BlockPos CENTER = new BlockPos(4, 1, 2);
    /** The village each running test made, so it can leave with the test: a village left behind keeps other tests' bells from founding villages. */
    private static final java.util.Map<GameTestHelper, VillageId> LIVING = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<GameTestHelper, java.util.List<BlockPos>> STANDING = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ContractBook.Limits GENEROUS = new ContractBook.Limits(64, 64, 64);
    private static final ContractPacing FAST = new ContractPacing(5, 24, 8);

    private ContractGameTests() {
    }

    /** A village with 1000 gold and some emeralds in its treasury, with the contracts running fast. */
    private static Village village(GameTestHelper helper, long treasury) {
        return village(helper, treasury, 1_000);
    }

    private static Village village(GameTestHelper helper, long treasury, long gold) {
        var level = helper.getLevel();
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), "Contratada",
                level.getSeed(), level.getGameTime());
        village.stockpile().deposit(GOLD, gold);
        village.stockpile().deposit(EMERALD, treasury);
        villages(helper).save(village);
        LIVING.put(helper, village.id());
        garrisoned(helper, village);
        var hub = ContractHub.current().orElseThrow();
        hub.pace(FAST);
        hub.limit(GENEROUS);
        return village;
    }

    private static ContractEntity contract(GameTestHelper helper, BlockPos pos, UUID owner, ContractMode mode) {
        helper.setBlock(pos, ContractBlocks.block());
        STANDING.computeIfAbsent(helper, key -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(pos);
        var contract = (ContractEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        contract.ownedBy(owner);
        contract.setItem(ContractEntity.TEMPLATE, new ItemStack(Items.GOLD_INGOT));
        if (mode == ContractMode.SELL) {
            contract.cycleMode();
        }
        return contract;
    }

    /** The test is over: its village goes with it. */
    private static void finish(GameTestHelper helper) {
        // The contracts go first: left standing, they would trade with the next village over.
        STANDING.getOrDefault(helper, java.util.List.of()).forEach(pos -> helper.setBlock(pos, Blocks.AIR));
        STANDING.remove(helper);
        var id = LIVING.remove(helper);
        if (id != null) {
            villages(helper).remove(id);
        }
    }

    private static Container container(GameTestHelper helper, BlockPos pos) {
        return (Container) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static long count(Container container, Item item) {
        long total = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            var stack = container.getItem(slot);
            if (stack.is(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static long count(GameTestHelper helper, Item item, BlockPos... positions) {
        long total = 0;
        for (var pos : positions) {
            var holder = container(helper, pos);
            if (holder instanceof ContractEntity contract) {
                // the template is a label, not stock
                var template = contract.getItem(ContractEntity.TEMPLATE);
                total += count(holder, item) - (template.is(item) ? template.getCount() : 0);
            } else {
                total += count(holder, item);
            }
        }
        return total;
    }

    /** A hopper feeding emeralds into the block below it. */
    private static void feeder(GameTestHelper helper, BlockPos pos, int emeralds) {
        helper.setBlock(pos, Blocks.HOPPER);
        ((HopperBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos))).setItem(0, new ItemStack(Items.EMERALD, emeralds));
    }

    /**
     * A funnel feeds a buy contract with emeralds and another funnel empties its output into a chest:
     * the village's gold and emeralds and what the contract and funnels hold stay what they were.
     */
    static void funnelsFeedAndEmptyAContract(GameTestHelper helper) {
        var village = village(helper, 0);
        var contract = BlockPos.ZERO.offset(4, 3, 2);
        var in = contract.above();
        var out = contract.below();
        var chest = out.below();
        contract(helper, contract, UUID.randomUUID(), ContractMode.BUY);
        feeder(helper, in, 64);
        helper.setBlock(out, Blocks.HOPPER);
        helper.setBlock(chest, Blocks.CHEST);
        var stock = village.id();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(count(helper, Items.GOLD_INGOT, chest) > 0, "the funnel should deliver gold to the chest"))
                .thenExecute(() -> {
                    var current = villages(helper).find(stock).orElseThrow();
                    long gold = count(helper, Items.GOLD_INGOT, in, contract, out, chest);
                    long emeralds = count(helper, Items.EMERALD, in, contract, out, chest);
                    helper.assertTrue(current.stockpile().amount(GOLD) + gold == 1_000, "gold is conserved: " + gold);
                    helper.assertTrue(current.stockpile().amount(EMERALD) + emeralds == 64, "emeralds are conserved: " + emeralds);
                    helper.assertTrue(gold > 0 && current.stockpile().amount(EMERALD) > 0, "the village was paid");
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /**
     * Two contracts in a chain, the output of a buy contract feeding a sell contract through a funnel:
     * no emerald is made, and the village keeps its books straight.
     */
    static void chainedContractsMakeNoProfit(GameTestHelper helper) {
        var village = village(helper, 100, 300);
        var owner = UUID.randomUUID();
        var buy = BlockPos.ZERO.offset(4, 4, 2);
        var in = buy.above();
        var middle = buy.below();
        var sell = middle.below();
        var out = sell.below();
        var chest = out.below();
        contract(helper, buy, owner, ContractMode.BUY);
        contract(helper, sell, owner, ContractMode.SELL);
        feeder(helper, in, 64);
        helper.setBlock(middle, Blocks.HOPPER);
        helper.setBlock(out, Blocks.HOPPER);
        helper.setBlock(chest, Blocks.CHEST);
        var id = village.id();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(count(helper, Items.EMERALD, chest) > 0, "the chain should pay out emeralds"))
                .thenExecute(() -> {
                    var current = villages(helper).find(id).orElseThrow();
                    long gold = count(helper, Items.GOLD_INGOT, in, buy, middle, sell, out, chest);
                    long emeralds = count(helper, Items.EMERALD, in, buy, middle, sell, out, chest);
                    helper.assertTrue(current.stockpile().amount(GOLD) + gold == 300, "gold is conserved: stock " + current.stockpile().amount(GOLD) + " + held " + gold + " [in " + count(helper, Items.GOLD_INGOT, in) + ", buy " + count(helper, Items.GOLD_INGOT, buy) + ", middle " + count(helper, Items.GOLD_INGOT, middle) + ", sell " + count(helper, Items.GOLD_INGOT, sell) + ", out " + count(helper, Items.GOLD_INGOT, out) + ", chest " + count(helper, Items.GOLD_INGOT, chest) + "; emeralds in " + count(helper, Items.EMERALD, in) + " buy " + count(helper, Items.EMERALD, buy) + " sell " + count(helper, Items.EMERALD, sell) + " out " + count(helper, Items.EMERALD, out) + " chest " + count(helper, Items.EMERALD, chest) + " treasury " + current.stockpile().amount(EMERALD) + "]");
                    helper.assertTrue(current.stockpile().amount(EMERALD) + emeralds == 164, "emeralds are conserved");
                    helper.assertTrue(emeralds <= 64, "a chain of contracts never makes a profit: " + emeralds + " emeralds out of 64");
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /**
     * With no room in the output nothing is taken from the input (R1.19); breaking the contract suspends
     * it and drops what it holds (R1.17, R1.24).
     */
    static void aFullOutputConsumesNothingAndBreakingDropsTheContents(GameTestHelper helper) {
        var village = village(helper, 0);
        var pos = BlockPos.ZERO.offset(4, 1, 2);
        var contract = contract(helper, pos, UUID.randomUUID(), ContractMode.BUY);
        for (int slot = ContractMenu.FIRST_OUTPUT; slot < ContractEntity.SIZE; slot++) {
            contract.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        contract.setItem(1, new ItemStack(Items.EMERALD, 10));
        var id = village.id();
        var contractId = contract.contractId();

        helper.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    var current = villages(helper).find(id).orElseThrow();
                    helper.assertTrue(contract.active(), "the contract is registered");
                    helper.assertTrue(contract.getItem(1).getCount() == 10 && current.stockpile().amount(GOLD) == 1_000
                            && current.stockpile().amount(EMERALD) == 0, "nothing is consumed without delivering");
                    helper.getLevel().destroyBlock(helper.absolutePos(pos), false);
                })
                .thenExecuteAfter(2, () -> {
                    var dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new net.minecraft.world.phys.AABB(helper.absolutePos(pos)).inflate(3));
                    helper.assertTrue(dropped.stream().anyMatch(item -> item.getItem().is(Items.EMERALD)), "what it held drops");
                    helper.assertTrue(ContractSavedData.of(helper.getLevel().getServer()).book().terms(contractId).suspended(),
                            "it is suspended, out of the limits, until its item is placed again");
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** A copy of a contract (same id) stands next to the original and does nothing; the original keeps working. */
    static void aCopyOfAContractIsInert(GameTestHelper helper) {
        var village = village(helper, 0);
        var owner = UUID.randomUUID();
        var original = BlockPos.ZERO.offset(3, 1, 2);
        var copy = BlockPos.ZERO.offset(5, 1, 2);
        var first = contract(helper, original, owner, ContractMode.BUY);
        var second = contract(helper, copy, owner, ContractMode.BUY);
        first.setItem(1, new ItemStack(Items.EMERALD, 20));
        // The copy starts with no payment, so it cannot trade before it becomes a copy.
        var id = village.id();
        var copiedIron = new long[1];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first.active(), "the original registers"))
                .thenExecute(() -> {
                    var data = first.saveWithFullMetadata(helper.getLevel().registryAccess());
                    second.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), data));
                    helper.assertTrue(second.contractId().equals(first.contractId()), "the copy carries the same id");
                    second.setItem(1, new ItemStack(Items.EMERALD, 20));
                    second.setItem(ContractEntity.TEMPLATE, new ItemStack(Items.GOLD_INGOT));
                    copiedIron[0] = count(second, Items.GOLD_INGOT);
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    helper.assertTrue(first.active() && !second.active(), "only the original works");
                    helper.assertTrue(second.lastClaim() == ContractBook.Claim.DUPLICATE, "the copy is refused as a duplicate");
                    helper.assertTrue(second.getItem(1).getCount() == 20 && count(second, Items.GOLD_INGOT) == copiedIron[0],
                            "the copy trades nothing");
                    helper.assertTrue(first.getItem(1).getCount() < 20, "the original trades");
                    var current = villages(helper).find(id).orElseThrow();
                    helper.assertTrue(current.stockpile().amount(GOLD) + count(helper, Items.GOLD_INGOT, original) == 1_000,
                            "gold is conserved");
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** An owner may hold only so many contracts: the next ones are refused and do nothing. */
    static void contractsPerOwnerAreLimited(GameTestHelper helper) {
        village(helper, 0);
        var hub = ContractHub.current().orElseThrow();
        var owner = UUID.randomUUID();
        var contracts = new ContractEntity[3];
        for (int i = 0; i < 3; i++) {
            contracts[i] = contract(helper, BlockPos.ZERO.offset(3 + i, 1, 2), owner, ContractMode.BUY);
        }
        // Claimed at once, in one go, so no other test can change the limits in between.
        hub.limit(new ContractBook.Limits(2, 64, 64));
        var level = helper.getLevel();
        boolean first = contracts[0].claim(level, hub);
        boolean second = contracts[1].claim(level, hub);
        boolean third = contracts[2].claim(level, hub);
        hub.limit(GENEROUS);

        helper.assertTrue(first && second && !third, "only two of three contracts of one owner work");
        helper.assertTrue(contracts[2].lastClaim() == ContractBook.Claim.TOO_MANY_FOR_OWNER, "the third is over the owner's limit");
        helper.assertTrue(!contracts[2].active(), "and does nothing");
        finish(helper);
        helper.succeed();
    }

    /** A contract, its owner and its village have a ceiling of trades per day. */
    static void dailyCeilingsHold(GameTestHelper helper) {
        var hub = ContractHub.current().orElseThrow();
        var owner = UUID.randomUUID();
        var villageId = new VillageId(UUID.randomUUID());
        long day = 10_000 + helper.getLevel().getGameTime();
        int done = 0;
        var contract = UUID.randomUUID();
        while (hub.spend(contract, owner, villageId, day)) {
            done++;
        }
        helper.assertTrue(done == hub.pacing().dailyTrades(), "one contract makes only its daily trades: " + done);
        int ownerDone = done;
        while (hub.spend(UUID.randomUUID(), owner, villageId, day)) {
            ownerDone++;
        }
        helper.assertTrue(ownerDone == ContractHub.OWNER_DAILY_TRADES, "an owner's contracts make only the owner's ceiling: " + ownerDone);
        helper.assertTrue(hub.spend(contract, owner, villageId, day + 1), "a new day starts again");
        finish(helper);
        helper.succeed();
    }

    /** Only plain stacks of what the mode pays with go in; what it pays out never does (R1.21). */
    static void onlyCleanPaymentIsAccepted(GameTestHelper helper) {
        village(helper, 0);
        var buy = contract(helper, BlockPos.ZERO.offset(4, 1, 2), UUID.randomUUID(), ContractMode.BUY);
        var sell = contract(helper, BlockPos.ZERO.offset(5, 1, 2), UUID.randomUUID(), ContractMode.SELL);
        var named = new ItemStack(Items.EMERALD);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Heirloom"));

        helper.assertTrue(buy.canPlaceItem(1, new ItemStack(Items.EMERALD)), "a buy contract takes emeralds");
        helper.assertTrue(!buy.canPlaceItem(1, new ItemStack(Items.GOLD_INGOT)), "a buy contract never takes the good it pays out");
        helper.assertTrue(!buy.canPlaceItem(1, named), "named emeralds are not payment");
        helper.assertTrue(!buy.canPlaceItem(ContractMenu.FIRST_OUTPUT, new ItemStack(Items.EMERALD)), "nobody puts things in the output");
        helper.assertTrue(sell.canPlaceItem(1, new ItemStack(Items.GOLD_INGOT)), "a sell contract takes the template good");
        helper.assertTrue(!sell.canPlaceItem(1, new ItemStack(Items.EMERALD)), "a sell contract never takes the emeralds it pays out");
        helper.assertTrue(!sell.canPlaceItem(1, new ItemStack(Items.IRON_INGOT)), "a sell contract takes only its good");
        var box = new ItemStack(Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND))));
        helper.assertTrue(!sell.canPlaceItem(1, box) && !buy.canPlaceItem(1, box), "a shulker box with contents is refused");
        finish(helper);
        helper.succeed();
    }

    private static long day(GameTestHelper helper) {
        return helper.getLevel().getGameTime() / com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY;
    }

    private static com.devscafe.citymustgrow.core.contract.ContractBook book(GameTestHelper helper) {
        return ContractSavedData.of(helper.getLevel().getServer()).book();
    }

    private static void clearOutputs(ContractEntity contract) {
        for (int slot = ContractMenu.FIRST_OUTPUT; slot < ContractEntity.SIZE; slot++) {
            contract.setItem(slot, ItemStack.EMPTY);
        }
    }

    /** What a villager offers, field by field, to compare before and after (R1.39). */
    private static java.util.List<String> offers(net.minecraft.world.entity.npc.villager.Villager villager) {
        return villager.getOffers().stream()
                .map(offer -> offer.getBaseCostA() + "+" + offer.getCostB() + ">" + offer.getResult() + " uses=" + offer.getUses()
                        + "/" + offer.getMaxUses() + " xp=" + offer.getXp() + " special=" + offer.getSpecialPriceDiff()
                        + " demand=" + offer.getDemand() + " mult=" + offer.getPriceMultiplier())
                .toList();
    }

    /**
     * R1.23 and R1.39: a contract buys a good villagers make only with a craftsman of the good's level
     * in the village (a shepherd for shears and wool), and only once it reached that level by trading;
     * it grows by trading, and the shepherd's own vanilla offers are left as they were.
     */
    static void aContractBuysOnlyWhatItsCraftsmenMakeAndGrowsUnderThem(GameTestHelper helper) {
        var village = village(helper, 0);
        var shears = ResourceId.parse("shears");
        var wool = ResourceId.parse("white_wool");
        village.stockpile().deposit(shears, 400);
        village.stockpile().deposit(wool, 400);
        villages(helper).save(village);
        var contract = contract(helper, BlockPos.ZERO.offset(4, 1, 2), UUID.randomUUID(), ContractMode.BUY);
        contract.setItem(ContractEntity.TEMPLATE, new ItemStack(Items.SHEARS));
        contract.setItem(1, new ItemStack(Items.EMERALD, 64));
        contract.setItem(2, new ItemStack(Items.EMERALD, 64));
        var shepherd = new net.minecraft.world.entity.npc.villager.Villager[1];
        var before = new java.util.ArrayList<java.util.List<String>>();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(contract.active()
                        && contract.pause() == com.devscafe.citymustgrow.core.contract.ContractPause.NO_CRAFTSMAN,
                        "without a shepherd it does not buy shears: " + contract.pause()))
                .thenExecute(() -> {
                    helper.assertTrue(contract.getItem(1).getCount() == 64, "and pays nothing");
                    var villager = helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, CENTER.above().east(2));
                    villager.setNoAi(true);
                    var profession = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.VILLAGER_PROFESSION)
                            .getOrThrow(net.minecraft.world.entity.npc.villager.VillagerProfession.SHEPHERD);
                    villager.setVillagerData(villager.getVillagerData().withProfession(profession).withLevel(2));
                    shepherd[0] = villager;
                    before.add(offers(villager));
                    contract.setItem(ContractEntity.TEMPLATE, new ItemStack(Items.WHITE_WOOL));
                })
                .thenWaitUntil(() -> helper.assertTrue(contract.pause() == com.devscafe.citymustgrow.core.contract.ContractPause.LEVEL_TOO_LOW,
                        "wool needs a level 2 contract: " + contract.pause()))
                .thenExecute(() -> contract.setItem(ContractEntity.TEMPLATE, new ItemStack(Items.SHEARS)))
                .thenWaitUntil(() -> {
                    clearOutputs(contract);
                    helper.assertTrue(book(helper).terms(contract.contractId()).level() >= 2,
                            "trading shears takes it to level 2: xp " + book(helper).terms(contract.contractId()).xp());
                })
                .thenExecute(() -> contract.setItem(ContractEntity.TEMPLATE, new ItemStack(Items.WHITE_WOOL)))
                .thenWaitUntil(() -> helper.assertTrue(count(contract, Items.WHITE_WOOL) - 1 > 0, "at level 2 it buys wool"))
                .thenExecute(() -> {
                    long xp = book(helper).terms(contract.contractId()).xp();
                    helper.assertTrue(xp < com.devscafe.citymustgrow.core.contract.ContractLevel.threshold(3),
                            "a level 2 shepherd never takes it past level 2: xp " + xp);
                    helper.assertTrue(offers(shepherd[0]).equals(before.get(0)), "the shepherd's own offers are untouched (R1.39)");
                    shepherd[0].discard();
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** R1.24: breaking a contract suspends it; its item carries its id, and placed again it recovers its XP. */
    static void aBrokenContractIsSuspendedAndItsItemRecoversIt(GameTestHelper helper) {
        village(helper, 0);
        var owner = UUID.randomUUID();
        var first = BlockPos.ZERO.offset(4, 1, 2);
        var second = BlockPos.ZERO.offset(6, 1, 2);
        var contract = contract(helper, first, owner, ContractMode.BUY);
        var id = contract.contractId();
        var dropped = new ItemStack[1];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(contract.active(), "the contract registers"))
                .thenExecute(() -> {
                    book(helper).update(id, book(helper).terms(id).withXp(80));
                    helper.getLevel().destroyBlock(helper.absolutePos(first), true);
                })
                .thenExecuteAfter(2, () -> {
                    var items = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new net.minecraft.world.phys.AABB(helper.absolutePos(first)).inflate(3),
                            item -> item.getItem().is(ContractBlocks.block().asItem()));
                    helper.assertTrue(!items.isEmpty(), "the contract drops as an item");
                    dropped[0] = items.get(0).getItem().copy();
                    items.forEach(net.minecraft.world.entity.Entity::discard);
                    helper.assertTrue(book(helper).terms(id).suspended() && book(helper).terms(id).xp() == 80,
                            "it is suspended and keeps its XP");
                    helper.setBlock(second, ContractBlocks.block());
                    STANDING.computeIfAbsent(helper, key -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(second);
                    var placed = (ContractEntity) helper.getLevel().getBlockEntity(helper.absolutePos(second));
                    placed.applyComponentsFromItemStack(dropped[0]);
                    placed.ownedBy(owner);
                    helper.assertTrue(placed.contractId().equals(id), "the item carries the contract's id");
                    helper.assertTrue(placed.claim(helper.getLevel(), ContractHub.current().orElseThrow())
                            && placed.lastClaim() == ContractBook.Claim.RECOVERED, "placed again, it is recovered: " + placed.lastClaim());
                    helper.assertTrue(!book(helper).terms(id).suspended() && book(helper).terms(id).xp() == 80,
                            "with the XP it had");
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** R1.24: a lease that ran out is paid from the emeralds in the contract (they leave the world); without enough, it pauses. */
    static void theLeaseIsPaidFromTheSlotsOrTheContractPauses(GameTestHelper helper) {
        var village = village(helper, 0);
        var contract = contract(helper, BlockPos.ZERO.offset(4, 1, 2), UUID.randomUUID(), ContractMode.BUY);
        var id = contract.contractId();
        var villageId = village.id();
        long rent = com.devscafe.citymustgrow.core.contract.ContractLease.rent(1);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(contract.active(), "the contract registers"))
                .thenExecute(() -> {
                    // The lease runs out first; only then the emeralds go in, so it cannot trade before.
                    book(helper).update(id, book(helper).terms(id).paidUntil(day(helper)));
                    contract.setItem(1, new ItemStack(Items.EMERALD, (int) rent - 1));
                })
                .thenWaitUntil(() -> helper.assertTrue(contract.pause() == com.devscafe.citymustgrow.core.contract.ContractPause.LEASE,
                        "the lease ran out and the rent is not there: " + contract.pause()))
                .thenExecute(() -> {
                    var current = villages(helper).find(villageId).orElseThrow();
                    helper.assertTrue(contract.getItem(1).getCount() == rent - 1 && current.stockpile().amount(GOLD) == 1_000,
                            "a paused contract neither pays nor trades");
                    contract.setItem(2, new ItemStack(Items.EMERALD, 10));
                })
                .thenWaitUntil(() -> helper.assertTrue(book(helper).terms(id).paidUntilDay() > day(helper), "the rent is paid"))
                .thenExecute(() -> {
                    var current = villages(helper).find(villageId).orElseThrow();
                    long held = count(helper, Items.EMERALD, BlockPos.ZERO.offset(4, 1, 2));
                    long gold = count(helper, Items.GOLD_INGOT, BlockPos.ZERO.offset(4, 1, 2));
                    helper.assertTrue(held + current.stockpile().amount(EMERALD) == rent - 1 + 10 - rent,
                            "the rent leaves the world, every other emerald is somewhere: held " + held + ", treasury "
                                    + current.stockpile().amount(EMERALD));
                    helper.assertTrue(gold + current.stockpile().amount(GOLD) == 1_000, "gold is conserved");
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }

    /** R1.25: the contract's own menu: inputs take only payment, outputs nothing, and its data is the server's view. */
    static void theContractScreenShowsWhatTheServerDecided(GameTestHelper helper) {
        village(helper, 0);
        var pos = BlockPos.ZERO.offset(4, 1, 2);
        var contract = contract(helper, pos, UUID.randomUUID(), ContractMode.BUY);
        contract.setItem(1, new ItemStack(Items.EMERALD, 30));
        var player = GameTestSupport.connectPlayer(helper, "Contratante");
        var at = helper.absolutePos(pos.south());
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        player.openMenu(contract);

        helper.startSequence()
                .thenExecute(() -> helper.assertTrue(player.containerMenu instanceof ContractMenu, "the contract opens its own menu"))
                .thenWaitUntil(() -> helper.assertTrue(((ContractMenu) player.containerMenu).get(ContractMenu.TRADES) > 0,
                        "the menu shows the trades made today"))
                .thenExecute(() -> {
                    var menu = (ContractMenu) player.containerMenu;
                    helper.assertTrue(menu.slots.size() == ContractMenu.SIZE + 36, "the contract's slots and the inventory");
                    helper.assertTrue(menu.getSlot(ContractMenu.FIRST_INPUT).mayPlace(new ItemStack(Items.EMERALD))
                            && !menu.getSlot(ContractMenu.FIRST_INPUT).mayPlace(new ItemStack(Items.GOLD_INGOT)),
                            "an input takes only the payment");
                    helper.assertTrue(!menu.getSlot(ContractMenu.FIRST_OUTPUT).mayPlace(new ItemStack(Items.EMERALD)),
                            "an output takes nothing");
                    helper.assertTrue(menu.get(ContractMenu.LEVEL) == 1 && menu.get(ContractMenu.TIER) == 0
                            && menu.get(ContractMenu.DAILY) == ContractHub.current().orElseThrow().pacing().dailyTrades()
                            && menu.get(ContractMenu.RENT) == com.devscafe.citymustgrow.core.contract.ContractLease.rent(1)
                            && menu.get(ContractMenu.LEASE_DAYS) > 0 && menu.get(ContractMenu.STOCK) < 1_000,
                            "level 1, a plain good, the base pace, the rent and the village's stock");
                    for (var reason : com.devscafe.citymustgrow.core.contract.ContractPause.values()) {
                        helper.assertTrue(ContractMenu.Pause.valueOf(reason.name()).name().equals(reason.name()),
                                "the screen knows every reason: " + reason);
                    }
                    helper.assertTrue(ContractMenu.Pause.values().length
                            == com.devscafe.citymustgrow.core.contract.ContractPause.values().length, "and no other");
                    player.closeContainer();
                    helper.getLevel().getServer().getPlayerList().remove(player);
                })
                .thenExecute(() -> finish(helper))
                .thenSucceed();
    }
}
