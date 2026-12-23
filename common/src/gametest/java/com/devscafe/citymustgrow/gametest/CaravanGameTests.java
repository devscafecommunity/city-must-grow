package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.persistence.NetworkSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;

/**
 * Physical caravans (Phase 5) on the 48x48 {@code citymustgrow:defense_area}, alone in their batch
 * ({@code citymustgrow:network_walk}): two loaded villages 40 blocks apart, a road between them and
 * a caravan of bread on it. The caravaneer walks it and delivers before the caravan's day; killed
 * on the way, the caravan is robbed.
 */
final class CaravanGameTests {

    private static final BlockPos GRANARY = new BlockPos(4, 1, 24);
    private static final BlockPos HAMLET = new BlockPos(44, 1, 24);
    private static final ResourceId BREAD = ResourceId.parse("bread");

    private CaravanGameTests() {
    }

    static void aCaravaneerWalksTheRoadAndDeliversEarly(GameTestHelper helper) {
        var scene = Scene.create(helper, "Andante");
        long departedOnDay = GameTime.day(helper.getLevel().getGameTime());

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(scene.caravaneer().isPresent(), "a caravaneer should take to the road"))
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.hamlet.stockpile().amount(BREAD) > 0, "the bread should reach the hamlet");
                    helper.assertTrue(scene.network().caravans().stream().noneMatch(caravan -> caravan.involves(scene.granary.id())),
                            "the caravan should be off the road");
                    helper.assertTrue(GameTime.day(helper.getLevel().getGameTime()) == departedOnDay,
                            "walked for real, it arrives before its day");
                    helper.assertTrue(scene.caravaneer().isEmpty(), "the caravaneer goes into the village");
                })
                .thenExecute(scene::close)
                .thenSucceed();
    }

    static void aCaravaneerKilledOnTheRoadRobsTheCaravan(GameTestHelper helper) {
        var scene = Scene.create(helper, "Assaltada");
        var link = Link.between(scene.granary.id(), scene.hamlet.id());
        scene.network().restoreAffinity(link, 5);
        // Its own caravan's: the road is the dimension's, and another test's caravan may still be on it.
        long carried = scene.network().caravans().stream()
                .filter(caravan -> caravan.involves(scene.granary.id()))
                .mapToLong(caravan -> caravan.goods().getOrDefault(BREAD, 0L))
                .sum();

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(scene.caravaneer().isPresent(), "a caravaneer should take to the road"))
                .thenExecute(() -> scene.caravaneer().orElseThrow().kill(helper.getLevel()))
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.network().caravans().stream().noneMatch(caravan -> caravan.involves(scene.granary.id())),
                            "the robbed caravan should be off the road");
                    helper.assertTrue(scene.hamlet.stockpile().amount(BREAD) == carried / 2,
                            "half the bread should still reach the hamlet, got " + scene.hamlet.stockpile().amount(BREAD)
                                    + " of " + carried);
                    helper.assertTrue(scene.network().affinity(link) < 5, "the attack should hurt the relation");
                })
                .thenExecute(scene::close)
                .thenSucceed();
    }

    private record Scene(GameTestHelper helper, Village granary, Village hamlet) {

        static Scene create(GameTestHelper helper, String name) {
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
            var granary = found(helper, "Celeiro " + name, GRANARY, 4);
            var hamlet = found(helper, "Aldeola " + name, HAMLET, 8);
            granary.stockpile().deposit(BREAD, 200);
            villages(helper).save(granary);
            helper.assertTrue(executeAt(helper, helper.absolutePos(GRANARY), "citymustgrow debug network road") == 1,
                    "a road should be planned between the two villages");
            helper.assertTrue(executeAt(helper, helper.absolutePos(GRANARY), "citymustgrow debug network trade") == 1,
                    "the granary should send a caravan of bread");
            return new Scene(helper, granary, hamlet);
        }

        VillageNetwork network() {
            return helper.getLevel().getDataStorage().computeIfAbsent(NetworkSavedData.TYPE).network();
        }

        Optional<Actor> caravaneer() {
            return helper.getEntities(ActorType.get(), new BlockPos(24, 1, 24), 32).stream()
                    .filter(actor -> actor.persona().filter(ResourceId.parse("citymustgrow:caravaneer")::equals).isPresent())
                    .findFirst();
        }

        void close() {
            caravaneer().ifPresent(Entity::discard);
            var dimension = helper.getLevel().getDataStorage().computeIfAbsent(NetworkSavedData.TYPE);
            dimension.network().forget(granary.id());
            dimension.network().forget(hamlet.id());
            villages(helper).remove(granary.id());
            villages(helper).remove(hamlet.id());
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        }

        private static Village found(GameTestHelper helper, String name, BlockPos relative, int population) {
            var level = helper.getLevel();
            var village = Village.found(new VillageId(UUID.randomUUID()),
                    VillageSite.at(SettlementScanner.position(helper.absolutePos(relative)), Landscape.PLAINS), name,
                    level.getSeed(), level.getGameTime());
            village.growPopulation(population);
            villages(helper).save(village);
            GameTestSupport.garrisoned(helper, village);
            return village;
        }
    }
}
