package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.worldgen.VillageNeighbours;
import com.devscafe.citymustgrow.common.worldgen.VillageStructure;
import com.devscafe.citymustgrow.core.village.IsolationLevels;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;

/**
 * Playtest 2026-12-20: a generated village's level comes from how remote it stands, read from the
 * seed (the game's own placement of its villages and the biomes there), not from luck nor from what
 * has been generated. Every shipped village reads it; the same village is as remote, and as high,
 * whenever it is asked; its neighbours are where the game would start its villages.
 */
final class VillageIsolationGameTests {

    private VillageIsolationGameTests() {
    }

    static void aGeneratedVillagesLevelIsReadFromHowRemoteItStands(GameTestHelper helper) {
        var level = helper.getLevel();
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (var key : List.of(BuiltinStructures.VILLAGE_PLAINS, BuiltinStructures.VILLAGE_DESERT, BuiltinStructures.VILLAGE_SAVANNA,
                BuiltinStructures.VILLAGE_SNOWY, BuiltinStructures.VILLAGE_TAIGA)) {
            var village = (VillageStructure) structures.getOrThrow(key).value();
            helper.assertTrue(village.byIsolation().enabled() && village.byIsolation().reach() == VillageNeighbours.REACH
                            && village.byIsolation().mostLevel() == 6,
                    key.identifier() + " reads its level from how remote it stands: " + village.byIsolation());
        }
        var plains = (VillageStructure) structures.getOrThrow(BuiltinStructures.VILLAGE_PLAINS).value();
        var generator = level.getChunkSource().getGenerator();
        var random = level.getChunkSource().randomState();
        var placement = VillageNeighbours.of(level.registryAccess(), plains).orElseThrow();
        // A village the game would start, far from the other tests.
        var cells = VillageNeighbours.cells(placement, level.getSeed(), new ChunkPos(9_000, 9_000), 2_048, generator, random).stream()
                .filter(cell -> cell.spot().isPresent()).toList();
        helper.assertTrue(!cells.isEmpty(), "the game would start villages round there");
        var spot = cells.getFirst().spot().orElseThrow();
        var chunk = cells.getFirst().start();
        // A village stands at the site the seed's survey chose, never far from the chunk the game starts it in.
        helper.assertTrue(Math.abs(spot.x() - chunk.getMiddleBlockX()) <= com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET
                        && Math.abs(spot.z() - chunk.getMiddleBlockZ()) <= com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET,
                "the site " + spot + " should lie near its start " + chunk);
        long began = System.nanoTime();
        var isolation = plains.isolation(level.registryAccess(), level.getSeed(), chunk, generator, random).orElseThrow();
        int born = plains.levelAt(level.registryAccess(), level.getSeed(), chunk, generator, random);
        long took = System.nanoTime() - began;
        var again = plains.isolation(level.registryAccess(), level.getSeed(), chunk, generator, random).orElseThrow();
        int bornAgain = plains.levelAt(level.registryAccess(), level.getSeed(), chunk, generator, random);
        com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("a village at {}: {} (remoteness {}), level {}, rated in {} us",
                spot, isolation, isolation.remoteness(), born, took / 1_000);

        helper.assertTrue(isolation.equals(again) && born == bornAgain, "the same village, the same isolation and level: "
                + isolation + " " + again + ", " + born + " " + bornAgain);
        // The vanilla villages' set keeps starts at least 8 chunks apart; nothing farther than the reach is looked at.
        helper.assertTrue(isolation.nearest() >= 8 * 16 - 16 - 2 * com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET && isolation.nearest() <= VillageNeighbours.REACH,
                "its nearest neighbour is where the game's spacing puts one: " + isolation);
        int odds = (int) Math.round(IsolationLevels.DEFAULT.odds(isolation).get(born - 1) * 100);
        helper.assertTrue(odds > 0, "level " + born + " is one the rules give such a village: " + IsolationLevels.DEFAULT.odds(isolation));
        helper.succeed();
    }
}
