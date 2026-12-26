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
        var cells = VillageNeighbours.cells(placement, level.getSeed(), new ChunkPos(9_000, 9_000), 2_048, generator, random, level).stream()
                .filter(cell -> cell.spot().isPresent()).toList();
        helper.assertTrue(!cells.isEmpty(), "the game would start villages round there");
        var spot = cells.getFirst().spot().orElseThrow();
        var chunk = cells.getFirst().start();
        // A village stands at the site the seed's survey chose, never far from the chunk the game starts it in.
        helper.assertTrue(Math.abs(spot.x() - chunk.getMiddleBlockX()) <= com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET
                        && Math.abs(spot.z() - chunk.getMiddleBlockZ()) <= com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET,
                "the site " + spot + " should lie near its start " + chunk);
        long began = System.nanoTime();
        var isolation = plains.isolation(level.registryAccess(), level.getSeed(), chunk, generator, random, level).orElseThrow();
        int born = plains.levelAt(level.registryAccess(), level.getSeed(), chunk, generator, random, level);
        long took = System.nanoTime() - began;
        var again = plains.isolation(level.registryAccess(), level.getSeed(), chunk, generator, random, level).orElseThrow();
        int bornAgain = plains.levelAt(level.registryAccess(), level.getSeed(), chunk, generator, random, level);
        com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("a village at {}: {} (remoteness {}), level {}, rated in {} us",
                spot, isolation, isolation.remoteness(), born, took / 1_000);

        helper.assertTrue(isolation.equals(again) && born == bornAgain, "the same village, the same isolation and level: "
                + isolation + " " + again + ", " + born + " " + bornAgain);
        // The vanilla villages' set keeps starts at least 8 chunks apart; nothing farther than the reach is looked at.
        helper.assertTrue(isolation.nearest() >= 8 * 16 - 16 - 2 * com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET && isolation.nearest() <= VillageNeighbours.REACH,
                "its nearest neighbour is where the game's spacing puts one: " + isolation);
        int odds = (int) Math.round(IsolationLevels.DEFAULT.odds(isolation).get(born - 1) * 100);
        helper.assertTrue(odds > 0, "level " + born + " is one the rules give such a village: " + IsolationLevels.DEFAULT.odds(isolation));
        // In this same test, not one of its own: one more test moves every other on the tests' grid (R0.18).
        aVillageWhoseStartIsNoPlaceMovesToTheLandNearbyInsteadOfVanishing(helper);
    }

    /** The seed the complaint was measured on (playtest 2026-12-22). */
    private static final long PLAYTEST_SEED = 20_261_220L;

    /**
     * Playtest 2026-12-22: four in five of the villages the seed promised were not there, because the
     * hall was seated in the middle of the chunk the game chose or not at all. On the overworld that
     * seed makes (its own generator, built here: the tests' world is flat), a start whose middle
     * seats no hall and that has land nearby keeps its village: the hall moves to the surveyed site,
     * never far from its start, on land the generator really makes dry there. The two villages that
     * did generate before are still there.
     */
    static void aVillageWhoseStartIsNoPlaceMovesToTheLandNearbyInsteadOfVanishing(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var plains = (VillageStructure) registries.lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS).value();
        var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD);
        var generator = new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(
                net.minecraft.world.level.biome.MultiNoiseBiomeSource.createFromPreset(
                        registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                                .getOrThrow(net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists.OVERWORLD)), settings);
        var random = net.minecraft.world.level.levelgen.RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE),
                PLAYTEST_SEED);
        var heights = VillageNeighbours.heights(generator);
        var placement = VillageNeighbours.of(registries, plains).orElseThrow();
        int sea = generator.getSeaLevel();

        var cells = VillageNeighbours.cells(placement, PLAYTEST_SEED, new ChunkPos(0, 0), 2_000, generator, random, heights);
        long inBiome = cells.stream().filter(cell -> cell.survey().biome()).count();
        long villages = cells.stream().filter(cell -> cell.spot().isPresent()).count();
        var moved = cells.stream()
                .filter(cell -> cell.spot().isPresent())
                .filter(cell -> com.devscafe.citymustgrow.common.worldgen.VillageSites.seat(generator, random, heights,
                        cell.start().getMiddleBlockX(), cell.start().getMiddleBlockZ(), sea).refusal()
                        != com.devscafe.citymustgrow.core.village.SiteSurvey.Refusal.NONE)
                .toList();
        com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("seed {}: {} starts, {} in a village's biome, {} villages, {} of them moved",
                PLAYTEST_SEED, cells.size(), inBiome, villages, moved.size());
        helper.assertTrue(villages * 10 >= inBiome * 6, "most starts in a village's biome should have a village: " + villages
                + " of " + inBiome);
        helper.assertTrue(!moved.isEmpty(), "some village of that seed stands where the middle of its chunk seats no hall");
        for (var chunk : List.of(new ChunkPos(5, 12), new ChunkPos(-63, -68))) {
            helper.assertTrue(cells.stream().anyMatch(cell -> cell.start().equals(chunk) && cell.spot().isPresent()),
                    "the village that started at " + chunk + " before the survey should still be there");
        }

        var cell = moved.getFirst();
        var site = cell.survey().site().orElseThrow();
        var hall = plains.plan(registries, PLAYTEST_SEED, cell.start(), generator, random, heights).orElse(null);
        helper.assertTrue(hall != null, "the start " + cell.start() + " has a site, so its village has a hall");
        var middle = hall.getBoundingBox().getCenter();
        helper.assertTrue(Math.abs(middle.getX() - site.x()) <= 1 && Math.abs(middle.getZ() - site.z()) <= 1,
                "the hall should stand at the surveyed site " + site + ", not at " + middle);
        helper.assertTrue((site.x() != cell.start().getMiddleBlockX() || site.z() != cell.start().getMiddleBlockZ())
                        && Math.abs(site.x() - cell.start().getMiddleBlockX()) <= com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET
                        && Math.abs(site.z() - cell.start().getMiddleBlockZ()) <= com.devscafe.citymustgrow.common.worldgen.VillageSites.MOST_OFFSET,
                "the site " + site + " should lie beside the middle of its start " + cell.start() + ", near it");
        // The survey never made a column; the one the generator really makes at the site is dry land at the hall's floor.
        var real = com.devscafe.citymustgrow.common.worldgen.NoiseTerrain.read(generator, random, heights, site.x(), site.z());
        helper.assertTrue(real.surface() == com.devscafe.citymustgrow.core.planning.Terrain.Surface.BUILDABLE
                        && real.groundY() >= sea - 1 && Math.abs(real.groundY() - site.floor()) <= 6,
                "the land the generator makes at the site should be dry and at the hall's floor " + site.floor() + ": " + real);
        helper.assertTrue(hall.lot().origin().y() == site.floor(), "the hall stands on the surveyed floor");
        // The same start asked again, and by another village of the set, gives the same site.
        var desert = (VillageStructure) registries.lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_DESERT).value();
        helper.assertTrue(desert.site(registries, PLAYTEST_SEED, cell.start(), generator, random, heights).equals(cell.survey()),
                "every village of the set reads the same survey of a start");
        int born = plains.levelAt(registries, PLAYTEST_SEED, cell.start(), generator, random, heights);
        int holds = plains.land(registries, PLAYTEST_SEED, cell.start(), generator, random, heights).mostLevel();
        helper.assertTrue(born >= 1 && born <= holds, "a village is never born at a level its land does not hold: " + born + " on " + holds);
        helper.succeed();
    }

    /** The seed read for {@link #aFlatWorldsVillageStandsOnItsRealGroundHoweverFirstItIsAsked}. */
    private static final long FLAT_SEED = 20_261_226L;

    /**
     * Playtest 2026-12-26: in a flat world, most of a region's villages stood far above their real
     * ground, one alone on it — because asking a village's level ({@link VillageStructure#levelAt})
     * surveys every neighbour within its reach ({@link VillageNeighbours#round}), and whichever of
     * them is surveyed first keeps its answer ({@link com.devscafe.citymustgrow.common.worldgen.VillageSites},
     * kept per seed and chunk, not per height read). A flat generator's own {@code getMinY} lies (0,
     * never the world's real one), so a survey taken on it floats some 63 blocks above the real flat
     * ground; asking a far neighbour's level before its own hall is ever planned must not leave it
     * such a survey to later stand on.
     */
    static void aFlatWorldsVillageStandsOnItsRealGroundHoweverFirstItIsAsked(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var plains = (VillageStructure) registries.lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS).value();
        var settings = net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings.getDefault(
                registries.lookupOrThrow(Registries.BIOME), registries.lookupOrThrow(Registries.STRUCTURE_SET),
                registries.lookupOrThrow(Registries.PLACED_FEATURE));
        var generator = new net.minecraft.world.level.levelgen.FlatLevelSource(settings);
        var noiseSettings = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD);
        var random = net.minecraft.world.level.levelgen.RandomState.create(noiseSettings.value(), registries.lookupOrThrow(Registries.NOISE),
                FLAT_SEED);
        // The real flat top: the highest configured layer, over the world's own (not the generator's) minY.
        int realTop = level.getMinY();
        var layers = settings.getLayers();
        for (int i = Math.min(layers.size() - 1, level.getHeight() - 1); i >= 0; i--) {
            if (layers.get(i) != null) {
                realTop = level.getMinY() + i + 1;
                break;
            }
        }
        com.devscafe.citymustgrow.common.worldgen.VillageSites.forget();
        var chunk = new ChunkPos(3_000, 3_000);
        // A neighbour's level is asked (as the game does for every village it grows) before this
        // chunk's own hall is ever planned: it must not leave a floating survey for later.
        plains.levelAt(registries, FLAT_SEED, chunk, generator, random, level);
        var hall = plains.plan(registries, FLAT_SEED, chunk, generator, random, level).orElseThrow(
                () -> new AssertionError("a flat, default-biome world should seat a hall here"));
        // Seat.STEEPEST (6): the most a seated hall's footprint may differ across its points.
        helper.assertTrue(Math.abs(hall.lot().origin().y() - realTop) <= 6,
                "the hall should stand on the real flat ground " + realTop + ", not at " + hall.lot().origin().y()
                        + " (asking its level first must not have floated it)");
        helper.succeed();
    }
}
