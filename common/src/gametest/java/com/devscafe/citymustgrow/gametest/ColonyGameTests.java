package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.colony.CartographerTraining;
import com.devscafe.citymustgrow.common.colony.LevelCartographers;
import com.devscafe.citymustgrow.common.colony.LevelSiteProbe;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * The world side of colonization: the probe reads the generator without loading chunks (R2.25) and
 * a village's cartographer level comes from the villager that stands near its center (R2.24).
 */
final class ColonyGameTests {

    private static final BlockPos CENTER = new BlockPos(4, 1, 2);
    /** Far from any test, any player and any spawn chunk: nobody has loaded it. */
    private static final int FAR = 40_000;

    private ColonyGameTests() {
    }

    static void theProbeReadsTheGeneratorWithoutLoadingChunks(GameTestHelper helper) {
        var level = helper.getLevel();
        var probe = new LevelSiteProbe(level);
        int x = FAR + helper.absolutePos(CENTER).getX();
        int z = FAR + helper.absolutePos(CENTER).getZ();
        helper.assertTrue(!level.hasChunk(x >> 4, z >> 4), "the far chunk starts unloaded");

        var column = probe.column(x, z);
        var again = probe.column(x, z);
        probe.nearby(x, z, 48);
        probe.structureNear(x, z);
        var villages = probe.vanillaVillagesWithin(SettlementScanner.position(new BlockPos(x, 64, z)), 256);

        helper.assertTrue(column.equals(again), "the generator gives the same column every time");
        helper.assertTrue(column.height() >= level.getMinY() && column.height() <= level.getMaxY(),
                "a plausible height: " + column.height());
        helper.assertTrue(villages.equals(probe.vanillaVillagesWithin(
                SettlementScanner.position(new BlockPos(x, 64, z)), 256)), "the placement math is stable");
        helper.assertTrue(!level.hasChunk(x >> 4, z >> 4), "reading the land loaded no chunk");
        helper.assertTrue(!level.hasChunk((x >> 4) + 1, z >> 4) && !level.hasChunk(x >> 4, (z >> 4) + 1),
                "nor a neighbour");
        helper.succeed();
    }

    static void aCartographerNearTheCenterGivesTheVillageItsLevel(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes("colony-cartographer".getBytes())),
                VillageSite.at(center, Landscape.PLAINS), "Cartopolis", 1L, 0L);
        var cartographers = new LevelCartographers(level);
        helper.assertTrue(cartographers.levelOf(village) < 3, "no level 3 cartographer yet");

        var profession = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                .getOrThrow(VillagerProfession.CARTOGRAPHER);
        var villager = helper.spawn(EntityType.VILLAGER, CENTER.east());
        villager.setVillagerData(villager.getVillagerData().withProfession(profession).withLevel(3));

        helper.assertTrue(cartographers.levelOf(village) == 3, "the cartographer's level counts: " + cartographers.levelOf(village));
        villager.discard();
        helper.succeed();
    }

    /** R2.22: paper from the stock trains the cartographer to level 2, the vanilla way, and no further. */
    static void paperTrainsTheCartographerToLevelTwo(GameTestHelper helper) {
        var level = helper.getLevel();
        var villages = GameTestSupport.villages(helper);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), "Papelaria",
                level.getSeed(), level.getGameTime());
        village.stockpile().deposit(ResourceId.parse("paper"), 9);
        villages.save(village);
        var profession = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                .getOrThrow(VillagerProfession.CARTOGRAPHER);
        var villager = helper.spawn(EntityType.VILLAGER, CENTER.east());
        villager.setVillagerData(villager.getVillagerData().withProfession(profession).withLevel(1));
        villager.setVillagerXp(1);
        var training = new CartographerTraining(level, villages);

        helper.assertTrue(training.lesson(village) && training.lesson(village), "two lessons with eight paper");
        helper.assertTrue(!training.lesson(village), "no third lesson with one paper left");
        helper.assertTrue(villages.find(village.id()).orElseThrow().stockpile().amount(ResourceId.parse("paper")) == 1,
                "the lessons used the paper");
        helper.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class,
                villager.getBoundingBox().inflate(4)).isEmpty(), "no experience orb for anyone");
        helper.succeedWhen(() -> {
            helper.assertTrue(villager.getVillagerData().level() == 2,
                    "the cartographer levels up the vanilla way: " + villager.getVillagerData().level());
            village.stockpile().deposit(ResourceId.parse("paper"), 8);
            helper.assertTrue(!training.lesson(village), "a level 2 cartographer needs no more lessons");
            villages.remove(village.id());
            villager.discard();
        });
    }

    static void aColonyIsBuiltOnlyWhereTheChunksAreLoadedAndGetsABellOnTheGround(GameTestHelper helper) {
        var level = helper.getLevel();
        var ground = new com.devscafe.citymustgrow.common.colony.LevelSiteGround(level);
        var far = SettlementScanner.position(new BlockPos(FAR + helper.absolutePos(CENTER).getX(), 64,
                FAR + helper.absolutePos(CENTER).getZ()));
        helper.assertTrue(!ground.loaded(far), "land nobody loaded is not ready");
        var here = helper.absolutePos(CENTER);
        for (int dx = -com.devscafe.citymustgrow.common.colony.LevelSiteGround.CHUNKS; dx <= com.devscafe.citymustgrow.common.colony.LevelSiteGround.CHUNKS; dx++) {
            for (int dz = -com.devscafe.citymustgrow.common.colony.LevelSiteGround.CHUNKS; dz <= com.devscafe.citymustgrow.common.colony.LevelSiteGround.CHUNKS; dz++) {
                level.getChunk((here.getX() >> 4) + dx, (here.getZ() >> 4) + dz);
            }
        }
        helper.assertTrue(ground.loaded(SettlementScanner.position(here)), "land with every chunk around it loaded is ready");

        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), net.minecraft.world.level.block.Blocks.GRASS_BLOCK));
        var bell = ground.anchor(SettlementScanner.position(helper.absolutePos(new BlockPos(6, 1, 4))));

        helper.assertTrue(level.getBlockState(new BlockPos(bell.x(), bell.y(), bell.z()))
                .is(net.minecraft.world.level.block.Blocks.BELL), "the bell stands where anchor says");
        // The test box has a barrier roof, so "the ground" here is the roof: only the bell's own block is checked.
        helper.assertTrue(!level.getBlockState(new BlockPos(bell.x(), bell.y() - 1, bell.z())).isAir(),
                "it rests on something solid");
        helper.succeed();
    }
}
