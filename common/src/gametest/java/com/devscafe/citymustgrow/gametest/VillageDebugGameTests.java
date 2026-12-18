package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;

/**
 * The debug commands that make a village what a test needs: its level, its people, its works
 * (started, finished, given up, taken down), a colony founded on the spot, friends and a crown.
 */
final class VillageDebugGameTests {

    private static final String VILLAGE = "citymustgrow debug village";
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    /** Far from the test grid and from the other tests' far-away villages. */
    private static final BlockPos FAR = new BlockPos(-300_000, 0, -11_000);
    private static final int APART = 200;
    private static final int SIDE = 23;
    private static final int ROOF = 6;
    /**
     * The works test needs room for a house within its walls (the box is walled with barriers: a
     * house outside it could never be walked to, so none is planned there), and no roof over it.
     */
    private static final int WIDE_SIDE = 47;
    private static final int WIDE_ROOF = 8;
    private static final BlockPos WIDE_CENTER = new BlockPos(24, 1, 24);

    private VillageDebugGameTests() {
    }

    static void debugCommandsShapeAVillageAndItsWorks(GameTestHelper helper) {
        clearWide(helper);
        var level = helper.getLevel();
        var dimension = dimension(helper);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        var center = helper.absolutePos(WIDE_CENTER);
        var name = "Oficina " + UUID.randomUUID().toString().substring(0, 8);
        executeAt(helper, center, "citymustgrow debug found " + name);
        var village = village(helper, name);
        garrisoned(helper, village);
        var wrong = new ArrayList<String>();

        check(wrong, executeAt(helper, center, VILLAGE) == 1, "debug village should describe the village");

        // Its level, up and down.
        check(wrong, executeAt(helper, center, VILLAGE + " level 4") == 1 && village.level() == VillageLevel.WALLED_TOWN,
                "level 4 should make it a walled town, not level " + village.level());
        check(wrong, executeAt(helper, center, VILLAGE + " level 99") == 0 && village.level() == VillageLevel.WALLED_TOWN,
                "there is no level 99: it should stay a walled town, not level " + village.level());
        check(wrong, executeAt(helper, center, VILLAGE + " level 2") == 1 && village.level() == VillageLevel.VILLAGE,
                "level 2 should bring it down to a village, not level " + village.level());

        // Its people.
        check(wrong, executeAt(helper, center, VILLAGE + " population 9") == 1 && village.population() == 9,
                "population 9 should count 9 people, not " + village.population());
        check(wrong, executeAt(helper, center, VILLAGE + " population 3") == 1 && village.population() == 3,
                "population 3 should count 3 people, not " + village.population());

        // A work started whatever it has, given up, started again and finished at once.
        check(wrong, executeAt(helper, center, VILLAGE + " stock clear") == 1 && village.stockpile().snapshot().values().stream()
                .allMatch(amount -> amount == 0), "stock clear should empty the stock: " + village.stockpile().snapshot());
        check(wrong, executeAt(helper, center, VILLAGE + " construct minecraft:nope") == 0, "there is no building minecraft:nope");
        check(wrong, executeAt(helper, center, VILLAGE + " construct citymustgrow:house") == 0 && village.construction().isEmpty(),
                "with nothing in stock a house should not start");
        check(wrong, executeAt(helper, center, VILLAGE + " construct citymustgrow:house free") == 1
                        && village.construction().filter(site -> site.lot().building().equals(HOUSE)).isPresent(),
                "construct free should start a house: " + village.construction());
        check(wrong, executeAt(helper, center, VILLAGE + " construct citymustgrow:house free") == 0,
                "a village with a work under way should not start another");
        check(wrong, executeAt(helper, center, VILLAGE + " abandon") == 1 && village.construction().isEmpty()
                && village.plan().lots().isEmpty(), "abandon should give the work up and free its lot: " + village.plan().lots());
        check(wrong, executeAt(helper, center, VILLAGE + " abandon") == 0, "with no work there is nothing to abandon");
        check(wrong, executeAt(helper, center, VILLAGE + " finish") == 0, "with no work there is nothing to finish");
        check(wrong, executeAt(helper, center, VILLAGE + " construct citymustgrow:house") == 1,
                "what the abandoned house gave back should pay for another: " + village.stockpile().snapshot());
        var lot = village.construction().map(Construction::lot);
        check(wrong, executeAt(helper, center, VILLAGE + " finish") == 1 && village.construction().isEmpty(),
                "finish should end the work: " + village.construction());
        check(wrong, lot.isPresent() && village.plan().lots().contains(lot.get()) && doors(level, lot.get()) >= 2
                        && works.of(village.id()).stream().anyMatch(work -> work.lot().equals(lot.get())),
                "the finished house should stand on its lot, door and all, and be known to the village: "
                        + lot.map(found -> doors(level, found) + " door blocks").orElse("no lot"));

        // The house taken down: not with whoever sleeps there left without a bed, unless forced.
        if (lot.isPresent()) {
            var inside = new BlockPos((lot.get().origin().x() + lot.get().maxX()) / 2, lot.get().origin().y() + 1,
                    (lot.get().origin().z() + lot.get().maxZ()) / 2);
            village.updateHomes(village.population());
            check(wrong, executeAt(helper, inside, VILLAGE + " demolish") == 0 && village.construction().isEmpty(),
                    "with no bed to spare the house should stay");
            check(wrong, executeAt(helper, inside, VILLAGE + " demolish force") == 1
                            && village.construction().filter(Construction::demolition).isPresent(),
                    "demolish force should start taking the house down: " + village.construction());
            check(wrong, executeAt(helper, inside, VILLAGE + " finish") == 1 && village.construction().isEmpty()
                            && village.plan().lots().isEmpty() && doors(level, lot.get()) == 0
                            && works.of(village.id()).isEmpty(),
                    "finish should take the house down and free its lot: " + village.plan().lots() + ", "
                            + doors(level, lot.get()) + " door blocks left");
            check(wrong, executeAt(helper, inside, VILLAGE + " demolish") == 0, "there is no building left to take down");
        }

        // A crown, and the village forgotten.
        var book = dimension.network().network().colonies();
        check(wrong, executeAt(helper, center, VILLAGE + " crown") == 1 && village.level() == VillageLevel.CAPITAL
                        && book.capitalOf(village.id()).filter(village.id()::equals).isPresent(),
                "crown should make it a capital and crown it: level " + village.level());
        check(wrong, executeAt(helper, center, VILLAGE + " crown") == 0, "a capital is not crowned twice");
        check(wrong, executeAt(helper, center, VILLAGE + " remove") == 1 && villages(helper).find(village.id()).isEmpty()
                        && book.capitalOf(village.id()).isEmpty(),
                "remove should forget the village and its crown");

        villages(helper).remove(village.id());
        dimension.network().forget(village.id());
        lot.ifPresent(found -> works.forget(village.id(), found));
        clearWide(helper);
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    static void debugCommandsFoundAColonyBefriendAndCrown(GameTestHelper helper) {
        var dimension = dimension(helper);
        var network = dimension.network().network();
        var tag = UUID.randomUUID().toString().substring(0, 8);
        var motherPos = helper.absolutePos(BlockPos.ZERO).offset(FAR);
        var colonyPos = motherPos.offset(APART, 0, 0);
        executeAt(helper, motherPos, "citymustgrow debug found Matriz " + tag);
        var mother = village(helper, "Matriz " + tag);
        garrisoned(helper, mother);
        var wrong = new ArrayList<String>();

        check(wrong, executeAt(helper, motherPos, "citymustgrow debug network befriend") == 0,
                "a village with no neighbour has no one to befriend");
        check(wrong, executeAt(helper, motherPos.offset(8, 0, 0), "citymustgrow debug colonize here Perto " + tag) == 0
                && villages(helper).all().stream().noneMatch(village -> village.name().equals("Perto " + tag)),
                "a colony 8 blocks from its parent should not be founded");
        check(wrong, executeAt(helper, colonyPos, "citymustgrow debug colonize here Filial " + tag) == 1,
                "colony here should found a colony of the nearest village");
        var colony = villages(helper).all().stream().filter(village -> village.name().equals("Filial " + tag)).findFirst();
        colony.ifPresent(found -> garrisoned(helper, found));
        check(wrong, colony.flatMap(found -> network.colonies().lineage(found.id()))
                        .filter(line -> line.generation() == 1 && line.parent().filter(mother.id()::equals).isPresent()).isPresent()
                        && network.colonies().coloniesOf(mother.id()).size() == 1,
                "the colony should be of its parent's line: " + colony.flatMap(found -> network.colonies().lineage(found.id())));

        if (colony.isPresent()) {
            var link = Link.between(mother.id(), colony.get().id());
            int most = dimension.network().settings().maxAffinity();
            check(wrong, executeAt(helper, motherPos, "citymustgrow debug network befriend") == 1 && network.affinity(link) == most,
                    "befriend should put the two at affinity " + most + ", not " + network.affinity(link));
            check(wrong, executeAt(helper, motherPos, VillageDebugGameTests.VILLAGE + " crown") == 1
                            && network.colonies().capitalOf(colony.get().id()).filter(mother.id()::equals).isPresent(),
                    "the colony should be of the kingdom its parent is crowned capital of: "
                            + network.colonies().capitalOf(colony.get().id()));
            check(wrong, executeAt(helper, colonyPos, VillageDebugGameTests.VILLAGE + " remove") == 1
                            && villages(helper).find(colony.get().id()).isEmpty() && network.affinity(link) == 0
                            && network.colonies().lineage(colony.get().id()).isEmpty(),
                    "remove should forget the colony, its line and its friendships");
        }

        for (var village : villages(helper).all().stream().filter(village -> village.name().endsWith(tag)).toList()) {
            dimension.network().forget(village.id());
            villages(helper).remove(village.id());
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    private static void check(List<String> wrong, boolean held, String otherwise) {
        if (!held) {
            wrong.add(otherwise);
        }
    }

    private static DimensionRuntime dimension(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension()).orElseThrow();
    }

    private static Village village(GameTestHelper helper, String name) {
        return villages(helper).all().stream().filter(village -> village.name().equals(name)).findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("no village " + name)));
    }

    /** Door blocks standing on the lot. */
    private static long doors(ServerLevel level, Lot lot) {
        var low = new BlockPos(lot.origin().x(), lot.origin().y() - 1, lot.origin().z());
        var high = new BlockPos(lot.maxX(), lot.origin().y() + 12, lot.maxZ());
        return BlockPos.betweenClosedStream(low, high).filter(pos -> level.getBlockState(pos).is(BlockTags.DOORS)).count();
    }

    /** Grass at the plot's floor and nothing above it. */
    private static void clearWide(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(WIDE_SIDE, WIDE_ROOF, WIDE_SIDE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(WIDE_SIDE, 0, WIDE_SIDE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static void clear(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(SIDE, ROOF, SIDE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(SIDE, 0, SIDE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }
}
