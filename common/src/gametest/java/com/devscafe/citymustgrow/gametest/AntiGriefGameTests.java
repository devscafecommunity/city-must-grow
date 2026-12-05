package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ClaimCheck;
import com.devscafe.citymustgrow.api.ClaimKind;
import com.devscafe.citymustgrow.api.Claims;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.work.LevelFields;
import com.devscafe.citymustgrow.common.work.LevelForest;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.work.FarmZone;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

/**
 * What villages leave alone (R1.7, R1.10, R2.2): trees close to anything built, crops outside the
 * village's own fields, and whatever a claim check protects.
 */
final class AntiGriefGameTests {

    private AntiGriefGameTests() {
    }

    static void treesNearBuildingsAndClaimsAreLeftAlone(GameTestHelper helper) {
        ground(helper);
        tree(helper, 6, 6);
        tree(helper, 18, 18);
        helper.setBlock(new BlockPos(8, 2, 6), Blocks.OAK_PLANKS);
        var forest = new LevelForest(helper.getLevel());
        var around = SettlementScanner.position(helper.absolutePos(new BlockPos(12, 1, 12)));

        var trees = forest.treesNear(around, 16).toList();
        helper.assertTrue(trees.size() == 1 && trees.getFirst().base().equals(
                        SettlementScanner.position(helper.absolutePos(new BlockPos(18, 1, 18)))),
                "only the tree away from the house is fair game: " + trees.size());

        ClaimCheck noFelling = (kind, area) -> kind != ClaimKind.FELL_TREE;
        Claims.register(noFelling);
        try {
            helper.assertTrue(forest.treesNear(around, 16).findAny().isEmpty(), "a claim check protects every tree");
        } finally {
            Claims.unregister(noFelling);
        }
        helper.succeed();
    }

    static void farmersLeavePlayerFarmsAndClaimsAlone(GameTestHelper helper) {
        ground(helper);
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(0, 1, 0))), Landscape.PLAINS),
                "Quintas", level.getSeed(), level.getGameTime());
        ripeCrop(helper, 3, 3);
        ripeCrop(helper, 22, 22);
        var fields = new LevelFields(level, crop -> FarmZone.contains(village, crop));
        var around = SettlementScanner.position(helper.absolutePos(new BlockPos(12, 1, 12)));

        var ripe = fields.ripeCropsNear(around, 40).toList();
        helper.assertTrue(ripe.size() == 1 && ripe.getFirst().equals(
                        SettlementScanner.position(helper.absolutePos(new BlockPos(3, 1, 3)))),
                "only the crop in the village's fields is harvested: " + ripe.size());
        helper.assertTrue(fields.harvest(SettlementScanner.position(helper.absolutePos(new BlockPos(22, 1, 22)))).isEmpty(),
                "a faraway crop cannot be harvested directly either");

        ClaimCheck noHarvest = (kind, area) -> kind != ClaimKind.HARVEST_CROP;
        Claims.register(noHarvest);
        try {
            helper.assertTrue(fields.ripeCropsNear(around, 40).findAny().isEmpty(), "a claim check protects crops");
        } finally {
            Claims.unregister(noHarvest);
        }
        helper.succeed();
    }

    static void claimedGroundIsNotBuildable(GameTestHelper helper) {
        ground(helper);
        var terrain = new LevelTerrain(helper.getLevel());
        var spot = SettlementScanner.position(helper.absolutePos(new BlockPos(10, 1, 10)));
        helper.assertTrue(terrain.column(spot.x(), spot.z()).surface() == Terrain.Surface.BUILDABLE,
                "open ground is buildable");

        ClaimCheck noBuilding = (kind, area) -> kind != ClaimKind.BUILD_LOT;
        Claims.register(noBuilding);
        try {
            helper.assertTrue(terrain.column(spot.x(), spot.z()).surface() == Terrain.Surface.BLOCKED,
                    "claimed ground is blocked");
        } finally {
            Claims.unregister(noBuilding);
        }
        helper.succeed();
    }

    private static void ground(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, 12, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static void tree(GameTestHelper helper, int x, int z) {
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(x, y, z), Blocks.OAK_LOG);
        }
        helper.setBlock(new BlockPos(x, 5, z), Blocks.OAK_LEAVES);
        helper.setBlock(new BlockPos(x - 1, 4, z), Blocks.OAK_LEAVES);
    }

    private static void ripeCrop(GameTestHelper helper, int x, int z) {
        helper.setBlock(new BlockPos(x, 0, z), Blocks.FARMLAND);
        helper.setBlock(new BlockPos(x, 1, z), ((CropBlock) Blocks.WHEAT).getStateForAge(CropBlock.MAX_AGE));
    }

    /** R3.1: a hostile sealed in a glass cell (mob farm, cage) is not a threat; one in the open is. */
    static void sealedInHostilesAreNotThreats(GameTestHelper helper) {
        ground(helper);
        var open = helper.spawn(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(3, 1, 3));
        var caged = helper.spawn(net.minecraft.world.entity.EntityType.HUSK, new BlockPos(15, 1, 15));
        for (int y = 1; y <= 3; y++) {
            for (var side : new BlockPos[] {new BlockPos(14, y, 15), new BlockPos(16, y, 15), new BlockPos(15, y, 14),
                    new BlockPos(15, y, 16)}) {
                helper.setBlock(side, Blocks.GLASS);
            }
        }
        helper.setBlock(new BlockPos(15, 3, 15), Blocks.GLASS);

        helper.assertTrue(com.devscafe.citymustgrow.common.defense.ThreatFilter.counts(open), "a husk in the open is a threat");
        helper.assertFalse(com.devscafe.citymustgrow.common.defense.ThreatFilter.counts(caged), "a husk sealed in glass is not");
        open.discard();
        caged.discard();
        helper.succeed();
    }

    /** R0.4: a bell with beds and a villager penned in a glass cell is not a village, and the command says why. */
    static void aPennedVillagerHallIsNotAVillage(GameTestHelper helper) {
        ground(helper);
        helper.setBlock(new BlockPos(12, 1, 12), Blocks.BELL);
        for (int i = 0; i < 3; i++) {
            helper.setBlock(new BlockPos(4 + i * 2, 1, 4), Blocks.RED_BED.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
        }
        var villager = helper.spawn(net.minecraft.world.entity.EntityType.VILLAGER, new BlockPos(20, 1, 20));
        villager.setNoAi(true);
        for (int y = 1; y <= 3; y++) {
            for (var side : new BlockPos[] {new BlockPos(19, y, 20), new BlockPos(21, y, 20), new BlockPos(20, y, 19),
                    new BlockPos(20, y, 21)}) {
                helper.setBlock(side, Blocks.GLASS);
            }
        }
        helper.setBlock(new BlockPos(20, 3, 20), Blocks.GLASS);

        var dimension = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension())
                .orElseThrow();
        var lines = dimension.explainSettlements(helper.absolutePos(new BlockPos(12, 1, 12)));
        helper.assertTrue(lines.stream().anyMatch(line -> line.contains("penned villagers")),
                "the explanation names the penned villagers: " + lines);
        villager.discard();
        helper.succeed();
    }

    /** R2.10: a bed under a ceiling or boxed in by blocks is not a usable home. */
    static void aBoxedInBedIsNotAUsableHome(GameTestHelper helper) {
        ground(helper);
        helper.setBlock(new BlockPos(12, 1, 12), Blocks.BELL);
        var head = Blocks.RED_BED.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
        // Tests share the world and run side by side, so a neighbour's beds can be in the bell's reach: count
        // what this test adds to the beds already there, not the total.
        var baseline = new java.util.concurrent.atomic.AtomicInteger(-1);
        helper.runAfterDelay(3, () -> {
            baseline.set(beds(helper));
            helper.setBlock(new BlockPos(4, 1, 4), head); // open: usable
            helper.setBlock(new BlockPos(8, 1, 4), head); // roofed: not usable
            helper.setBlock(new BlockPos(8, 2, 4), Blocks.STONE);
            helper.setBlock(new BlockPos(4, 1, 8), head); // walled in on every side: not usable
            for (var side : new BlockPos[] {new BlockPos(3, 1, 8), new BlockPos(5, 1, 8), new BlockPos(4, 1, 7), new BlockPos(4, 1, 9)}) {
                helper.setBlock(side, Blocks.STONE);
            }
        });

        helper.succeedWhen(() -> {
            helper.assertTrue(baseline.get() >= 0, "beds not placed yet");
            helper.assertTrue(beds(helper) == baseline.get() + 1,
                    "only the open bed counts as a home: " + baseline.get() + " before, " + beds(helper) + " after");
        });
    }

    /** Beds the bell's settlement counts, as the debug explanation says. */
    private static int beds(GameTestHelper helper) {
        var dimension = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(helper.getLevel().dimension()).orElseThrow();
        var matcher = java.util.regex.Pattern.compile(": (\\d+) beds,")
                .matcher(String.join("\n", dimension.explainSettlements(helper.absolutePos(new BlockPos(12, 1, 12)))));
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
    }
}
