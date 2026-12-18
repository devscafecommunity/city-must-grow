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
}
