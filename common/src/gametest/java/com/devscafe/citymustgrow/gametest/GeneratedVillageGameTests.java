package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.building.GeneratedHall;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.common.worldgen.FoundingHallPiece;
import com.devscafe.citymustgrow.common.worldgen.VillageStructure;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.Entity;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.AABB;

/**
 * The villages the world generates are ours under vanilla's names (decision geracao-de-vilas):
 * each vanilla village structure is our type, still in the village tag; and the village is born
 * with its level-1 town hall, its bell, its beds and its people, and takes the hall as its own.
 */
final class GeneratedVillageGameTests {

    /** The height of {@code citymustgrow:defense_area}: its barrier ceiling. */
    private static final int ROOF = 8;
    private static final int SIZE = 47;
    private static final BlockPos ORIGIN = new BlockPos(16, 0, 16);

    private GeneratedVillageGameTests() {
    }

    static void theVanillaVillagesAreOursUnderTheirNames(GameTestHelper helper) {
        var structures = helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (var key : List.of(BuiltinStructures.VILLAGE_PLAINS, BuiltinStructures.VILLAGE_DESERT, BuiltinStructures.VILLAGE_SAVANNA,
                BuiltinStructures.VILLAGE_SNOWY, BuiltinStructures.VILLAGE_TAIGA)) {
            var structure = structures.getOrThrow(key);
            helper.assertTrue(structure.value() instanceof VillageStructure, key.identifier() + " should be our village");
            helper.assertTrue(structure.is(StructureTags.VILLAGE), key.identifier() + " should still be a village to the game");
        }
        var plains = (VillageStructure) structures.getOrThrow(BuiltinStructures.VILLAGE_PLAINS).value();
        var desert = (VillageStructure) structures.getOrThrow(BuiltinStructures.VILLAGE_DESERT).value();
        helper.assertTrue(plains.landscape() == Landscape.PLAINS && desert.landscape() == Landscape.DESERT,
                "each village is built for its landscape");
        helper.succeed();
    }

    /**
     * The founding hall stands where it was planned: a bell, its beds and the village's ten founders
     * (more than the beds: the rest camp till the first houses go up), every bed with someone by it.
     * The village found at its bell takes it as its town hall, with no plot set aside for another.
     */
    static void aGeneratedVillageIsBornWithItsTownHall(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(SIZE, ROOF, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(SIZE, 0, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var recipe = FoundingHall.recipe(Landscape.PLAINS, 42).orElseThrow().id();
        var origin = helper.absolutePos(ORIGIN);
        var piece = FoundingHallPiece.planned(recipe, origin, 1);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.reach(), new ChunkPos(origin), origin);

        var box = piece.getBoundingBox();
        var blocks = BlockPos.betweenClosedStream(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                .map(BlockPos::immutable).toList();
        var bells = blocks.stream().filter(pos -> level.getBlockState(pos).is(Blocks.BELL)).toList();
        long beds = blocks.stream().map(level::getBlockState)
                .filter(state -> state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD).count();
        var area = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
        var people = level.getEntitiesOfClass(Actor.class, area, Actor::townsfolk);
        helper.assertTrue(bells.size() == 1, "the hall should hang one bell, not " + bells.size());
        helper.assertTrue(beds == FoundingHall.BEDS, "the hall should have " + FoundingHall.BEDS + " beds, not " + beds);
        helper.assertTrue(people.size() == FoundingHall.FOUNDERS, "the village should be born with "
                + FoundingHall.FOUNDERS + " people, not " + people.size());
        long byABed = blocks.stream()
                .filter(pos -> level.getBlockState(pos).getBlock() instanceof BedBlock
                        && level.getBlockState(pos).getValue(BedBlock.PART) == BedPart.HEAD)
                .filter(bed -> people.stream().anyMatch(person -> person.blockPosition().closerThan(bed, 3)))
                .count();
        helper.assertTrue(byABed == FoundingHall.BEDS, "someone should stand by every bed, only " + byABed + " do");

        var bell = bells.getFirst();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(bell), Landscape.PLAINS), "Berço Teste", level.getSeed(),
                level.getGameTime());
        village.growPopulation(FoundingHall.FOUNDERS);
        villages(helper).save(village);
        var found = GeneratedHall.adopt(level, village, piece);

        helper.assertTrue(TownHall.built(village).equals(java.util.Optional.of(piece.lot())),
                "the village should take the hall it was born with: " + village.plan().lots());
        helper.assertTrue(Plots.plotFor(village.plan(), TownHall.ID).isEmpty(), "no plot is set aside for another hall");
        helper.assertTrue(found.blueprint().equals(recipe) && found.rotation() == 1, "the hall keeps the blueprint it was built from");
        var center = village.site().center();
        var at = new BlockPos(center.x(), center.y(), center.z());
        helper.assertTrue(level.getBlockState(at).is(Blocks.BELL), "the village's bell rings at its center, " + at.toShortString());
        helper.assertTrue(piece.lot().distanceSquaredTo(center) == 0, "the bell is in the hall");

        villages(helper).remove(village.id());
        people.forEach(Entity::discard);
        blocks.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
        helper.succeed();
    }

    /**
     * Playtest 2026-12-26: a hall generated far from wherever a player ever walked stood with
     * nobody home as far as the mod's own systems knew -- {@code citymustgrow_villages.dat} held
     * nothing, though the hall, its bell and its founders were all really there (confirmed on the
     * owner's own SKLauncher saves: the hall at a site the isolation check had pushed off the
     * near-spawn candidate, with no village ever recorded for it). A hall's own postProcess now
     * founds its village right there, with no player, no detectAroundPlayers tick, nothing but the
     * piece itself (this test never connects one, the way GameTests normally don't). Built far from
     * the other tests (as {@link #aGeneratedVillageGrowsToTheLevelOfItsDataPackAndIsTakenAsIt} is):
     * a hall placed in this file's own shared ground would stand within
     * {@link com.devscafe.citymustgrow.core.app.SettlementDetector#MIN_SPACING} of whatever other
     * test's village the batch run placed next to it, and the detector would (rightly) refuse it a
     * second village of its own.
     */
    static void aHallGeneratedWithNoPlayerAnywhereNearStillFoundsItsVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        int x = 1_248;
        int z = 1_456;
        int top = generator.getFirstOccupiedHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                level, randomState);
        var origin = new BlockPos(x, top, z);
        var recipe = FoundingHall.recipe(Landscape.PLAINS, 43).orElseThrow().id();
        var piece = FoundingHallPiece.planned(recipe, origin, 1);
        var reach = piece.reach();
        for (int cx = reach.minX() >> 4; cx <= reach.maxX() >> 4; cx++) {
            for (int cz = reach.minZ() >> 4; cz <= reach.maxZ() >> 4; cz++) {
                level.getChunk(cx, cz);
                var chunk = new net.minecraft.world.level.levelgen.structure.BoundingBox(cx << 4, level.getMinY(), cz << 4,
                        (cx << 4) + 15, level.getMaxY(), (cz << 4) + 15);
                var at = new ChunkPos(cx, cz);
                if (piece.getBoundingBox().intersects(chunk)) {
                    piece.postProcess(level, level.structureManager(), generator, level.getRandom(), chunk, at, at.getWorldPosition());
                }
            }
        }

        var bell = piece.bell().orElseThrow();
        var found = villages(helper).all().stream()
                .filter(candidate -> candidate.site().center().equals(SettlementScanner.position(bell))).toList();
        helper.assertTrue(found.size() == 1, "the hall's own village should be found, no player anywhere near it: "
                + villages(helper).all().stream().map(Village::name).toList());
        var village = found.getFirst();
        helper.assertTrue(village.population() >= FoundingHall.FOUNDERS,
                "it should start with its founders, got " + village.population());

        villages(helper).remove(village.id());
        var box = piece.getBoundingBox();
        var people = level.getEntitiesOfClass(Actor.class,
                new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1), Actor::townsfolk);
        people.forEach(Entity::discard);
        BlockPos.betweenClosedStream(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                .forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
        helper.succeed();
    }

    /**
     * Formula das vilas, step 3: a village the world generates grows, before anyone finds it, to the
     * level its data pack asks (the shipped villages: 3). Its structure holds its hall, a building for
     * each lot its dry run left standing (the storehouse and the builder's workshop the level asks
     * among them, none overlapping another) and its footpaths; each chunk places its share; and the
     * village found at its bell takes every building as its own, at that level. Built far from the
     * other tests, on the land the world's generator gives there.
     */
    static void aGeneratedVillageGrowsToTheLevelOfItsDataPackAndIsTakenAsIt(GameTestHelper helper) {
        var level = helper.getLevel();
        var structure = (VillageStructure) level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(BuiltinStructures.VILLAGE_PLAINS).value();
        helper.assertTrue(structure.grownToLevel() == 3, "the shipped villages grow to level 3, not " + structure.grownToLevel());
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        FoundingHallPiece hall = null;
        for (int tries = 0; hall == null && tries < 16; tries++) {
            hall = structure.plan(level.registryAccess(), level.getSeed(), new ChunkPos(1_250 + tries * 7, 1_250), generator, randomState, level).orElse(null);
        }
        helper.assertTrue(hall != null, "no dry land for a village out there");
        // The hall's floor takes the place of the land's top block, not the one under it (playtest
        // 2026-12-19: halls and fields sunk a block, the fields' strips with no way out).
        var lot = hall.lot();
        int top = generator.getFirstOccupiedHeight(lot.origin().x() + lot.width() / 2, lot.origin().z() + lot.depth() / 2,
                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
        helper.assertTrue(hall.lot().origin().y() == top, "the hall should stand on the land at " + top + ", not "
                + hall.lot().origin().y());
        long began = System.nanoTime();
        var grown = com.devscafe.citymustgrow.common.worldgen.GrownVillage.grow(
                com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().content(), hall, hall.bell().orElseThrow(),
                Landscape.PLAINS, 3, level.getSeed(), generator, randomState, level, level.getServer().getStructureManager());
        com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("dry run: {} after {} steps, level {}, {} people, {} beds, hall {}, last {}",
                grown.stop(), grown.steps().size(), grown.village().level(), grown.village().population(), grown.village().homes(),
                hall.lot(), grown.steps().isEmpty() ? "-" : grown.steps().getLast() + " tried " + grown.lastTried());
        var pieces = com.devscafe.citymustgrow.common.worldgen.GrownVillage.pieces(hall, Landscape.PLAINS, 3, level.getSeed(),
                generator, randomState, level, level.getServer().getStructureManager());
        long took = (System.nanoTime() - began) / 1_000_000;
        var buildings = pieces.stream().filter(com.devscafe.citymustgrow.common.worldgen.GrownBuildingPiece.class::isInstance)
                .map(com.devscafe.citymustgrow.common.worldgen.GrownBuildingPiece.class::cast).toList();
        var kinds = buildings.stream().map(piece -> piece.lot().building().toString()).toList();
        com.devscafe.citymustgrow.common.CityMustGrow.LOG.info("a generated village grew to level 3 in {} ms: {}", took, kinds);
        helper.assertTrue(buildings.stream().allMatch(piece -> piece.villageLevel() == 3), "the village reached level 3: " + kinds);
        helper.assertTrue(kinds.contains("citymustgrow:storehouse") && kinds.contains("citymustgrow:builders_workshop"),
                "level 3 asks for a storehouse and a builder's workshop: " + kinds);
        helper.assertTrue(pieces.stream().anyMatch(com.devscafe.citymustgrow.common.worldgen.VillageWayPiece.class::isInstance),
                "its footpaths are a piece too");
        var boxes = new java.util.ArrayList<net.minecraft.world.level.levelgen.structure.BoundingBox>();
        boxes.add(hall.getBoundingBox());
        buildings.forEach(piece -> boxes.add(piece.getBoundingBox()));
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                helper.assertTrue(!boxes.get(i).intersects(boxes.get(j)), "two buildings overlap: " + boxes.get(i) + " " + boxes.get(j));
            }
        }

        // Each chunk places its share, as the world's generator does.
        var all = new java.util.ArrayList<net.minecraft.world.level.levelgen.structure.StructurePiece>();
        all.add(hall);
        all.addAll(pieces);
        var reach = net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingBoxes(
                all.stream().map(net.minecraft.world.level.levelgen.structure.StructurePiece::getBoundingBox).toList()).orElseThrow();
        for (int cx = reach.minX() >> 4; cx <= reach.maxX() >> 4; cx++) {
            for (int cz = reach.minZ() >> 4; cz <= reach.maxZ() >> 4; cz++) {
                level.getChunk(cx, cz);
                var chunk = new net.minecraft.world.level.levelgen.structure.BoundingBox(cx << 4, level.getMinY(), cz << 4,
                        (cx << 4) + 15, level.getMaxY(), (cz << 4) + 15);
                var at = new ChunkPos(cx, cz);
                for (var piece : all) {
                    if (piece.getBoundingBox().intersects(chunk)) {
                        piece.postProcess(level, level.structureManager(), generator, level.getRandom(), chunk, at, at.getWorldPosition());
                    }
                }
            }
        }
        for (var piece : buildings) {
            var box = piece.getBoundingBox();
            long solid = BlockPos.betweenClosedStream(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                    .filter(pos -> !level.getBlockState(pos).isAir()).count();
            helper.assertTrue(solid > 20, piece.lot().building() + " should stand at " + box + ", " + solid + " blocks");
        }

        var bell = hall.bell().orElseThrow();
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(bell), Landscape.PLAINS),
                "Crescida Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var found = GeneratedHall.adopt(level, village, hall, buildings);
        helper.assertTrue(village.level() == 3 && found.level() == 3, "the village is found at the level it grew to: " + village.level());
        helper.assertTrue(found.grown().size() == buildings.size(), "every building it grew is its own: " + found.grown().size()
                + " of " + buildings.size());
        helper.assertTrue(buildings.stream().allMatch(piece -> village.plan().lots().contains(piece.lot())),
                "the village's plan holds every building it grew");
        villages(helper).remove(village.id());
        helper.succeed();
    }
}
