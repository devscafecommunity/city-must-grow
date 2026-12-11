package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.census.LevelCensus;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

/**
 * The village's population is its people by name, and they are the villagers one meets: villagers
 * of the land are taken in and named, a child born in the simulation gets a baby villager by a bed,
 * and a villager gone for good is a death in the census.
 */
final class CensusGameTests {

    /** Only the villagers of this plot are the village's. */
    private static final int PLOT_RADIUS = 7;

    private CensusGameTests() {
    }

    static void theCensusNamesItsVillagersGivesTheBornABodyAndCountsTheDead(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        helper.setBlock(new BlockPos(12, 1, 5), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Censo", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var first = villager(helper, new BlockPos(5, 1, 4));
        var second = villager(helper, new BlockPos(6, 1, 4));
        var census = new LevelCensus(level, villages(helper), PLOT_RADIUS);

        census.reconcile(village);
        helper.assertTrue(village.population() == 2, "the two villagers of the land are its people, got "
                + village.population());
        for (var villager : new Villager[] {first, second}) {
            var person = village.census().byBody(villager.getUUID());
            helper.assertTrue(person.isPresent(), "every villager of the land is in the census");
            helper.assertTrue(villager.getCustomName() != null
                    && villager.getCustomName().getString().equals(person.get().fullName()),
                    "a villager wears its inhabitant's name, got " + villager.getCustomName());
        }

        var couple = village.census().livingPeople();
        village.census().marry(couple.get(0).id(), couple.get(1).id());
        village.bear(1);
        for (int step = 0; step <= 2; step++) {
            census.reconcile(village);
        }
        var babies = level.getEntitiesOfClass(Villager.class, new AABB(helper.absolutePos(new BlockPos(8, 1, 5))).inflate(PLOT_RADIUS),
                Villager::isBaby);
        helper.assertTrue(babies.size() == 1, "the child born in the simulation is a baby villager now, got " + babies.size());
        var child = village.census().byBody(babies.getFirst().getUUID()).orElseThrow();
        helper.assertTrue(child.parents().size() == 2 && babies.getFirst().getCustomName() != null,
                "the baby is named and has two parents: " + child);
        helper.assertTrue(village.population() == 3, "three people, got " + village.population());

        second.discard();
        for (int step = 0; step < 3; step++) {
            census.reconcile(village);
        }
        helper.assertTrue(village.population() == 2, "a villager gone for good is dead, got " + village.population());
        var dead = village.census().people().stream().filter(person -> person.state() == Inhabitant.State.DEAD).toList();
        helper.assertTrue(dead.size() == 1, "the dead is remembered (the child's parent), got " + dead);

        babies.getFirst().discard();
        villages(helper).remove(village.id());
        helper.succeed();
    }

    private static Villager villager(GameTestHelper helper, BlockPos at) {
        var villager = helper.spawn(EntityType.VILLAGER, at);
        villager.setNoAi(true);
        return villager;
    }
}
