package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.colony.LevelCartographers;
import com.devscafe.citymustgrow.common.colony.LevelSiteProbe;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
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
}
