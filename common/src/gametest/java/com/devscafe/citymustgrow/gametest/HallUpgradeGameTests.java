package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.Fittings;
import com.devscafe.citymustgrow.common.building.GeneratedHall;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.common.worldgen.FoundingHallPiece;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Playtest (2026-12-20): the town hall a village was born with, torn down to rise again as a manor,
 * left its lot dead: what the old hall was made of stood on, and nothing more was ever built there.
 * The village grows its generated hall into a manor, and the hall's blocks go as the manor goes up.
 */
final class HallUpgradeGameTests {

    /** The height of {@code citymustgrow:defense_area}: its barrier ceiling. */
    private static final int ROOF = 8;
    private static final int SIZE = 47;
    /** Above the area's ceiling, as high as a manor reaches. */
    private static final int SKY = 32;
    private static final BlockPos ORIGIN = new BlockPos(16, 0, 16);

    private HallUpgradeGameTests() {
    }

    /**
     * A generated village's hall becomes its manor where it stands: every block of the old hall the
     * manor does not build over is gone (its floor ground again), the manor stands as planned, and
     * the village pays only the difference.
     */
    static void aGeneratedHallGrownIntoAManorLeavesNothingOfItselfBehind(GameTestHelper helper) {
        var level = helper.getLevel();
        clear(helper);
        var recipe = FoundingHall.recipe(Landscape.PLAINS, 42).orElseThrow().id();
        var origin = helper.absolutePos(ORIGIN);
        var piece = FoundingHallPiece.planned(recipe, origin, 1);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.reach(), new ChunkPos(origin), origin);
        var box = piece.getBoundingBox();
        level.getEntitiesOfClass(Actor.class, new AABB(box.minX() - 2, box.minY(), box.minZ() - 2, box.maxX() + 3,
                box.maxY() + 3, box.maxZ() + 3), Actor::townsfolk).forEach(Entity::discard);
        var bell = piece.bell().orElseThrow();
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(bell), Landscape.PLAINS),
                "Solar Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var found = GeneratedHall.adopt(level, village, piece);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        works.finished(village.id(), found.lot(), found.blueprint(), found.rotation());
        TownHall.furnish(level, village, found.lot());
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        village.updateHomes(village.population() + 8);

        var dimension = dimension(helper);
        var blueprints = new TemplateBlueprints(level.getServer());
        var hall = blueprints.find(found.blueprint()).orElseThrow();
        var stations = Fittings.stationsIn(level, found.lot(), hall.blueprint().height()).size();
        var attempt = dimension.growth().force(village, VillageLevel.MANOR, true);
        var site = village.construction();
        if (attempt.isEmpty() || attempt.get().outcome() != Outcome.STARTED || site.isEmpty()) {
            cleanUp(helper, village, works, found.lot());
            helper.fail("the village should start its manor: " + attempt);
            return;
        }
        var manor = blueprints.find(site.get().blueprint()).orElseThrow();
        var lot = site.get().lot();
        int rotation = site.get().rotation();
        // A workstation of the hall stands where a wall of the manor goes: it is in the builder's way like the hall itself.
        var inTheWay = manor.blueprint().placements().stream()
                .filter(placement -> placement.kind() == Placement.Kind.SOLID && placement.y() == 1)
                .map(placement -> pos(Orientation.place(lot, manor.blueprint(), rotation, placement)))
                .filter(at -> Fittings.on(found.lot(), at) && level.getBlockState(at).isAir())
                .findFirst();
        inTheWay.ifPresent(at -> level.setBlockAndUpdate(at, Blocks.LECTERN.defaultBlockState()));
        dimension.physicalWork().finishNow(village);
        boolean cleared = inTheWay.map(at -> !level.getBlockState(at).is(Blocks.LECTERN)).orElse(false);
        boolean replaces = site.get().replaces().isPresent();

        var covered = new HashSet<BlockPos>();
        manor.blueprint().placements().forEach(placement -> covered.add(pos(Orientation.place(lot, manor.blueprint(), rotation, placement))));
        var leftovers = new ArrayList<String>();
        for (var placement : hall.blueprint().placements()) {
            var at = pos(Orientation.place(found.lot(), hall.blueprint(), found.rotation(), placement));
            if (!placement.kind().builds() || covered.contains(at)) {
                continue;
            }
            var state = level.getBlockState(at);
            boolean gone = placement.y() == 0 ? state.is(BlockTags.DIRT) || state.isAir() : state.isAir();
            if (!gone) {
                leftovers.add(at.toShortString() + " " + state.getBlock());
            }
        }
        // The old hall's workstations, past the manor's ground, went with it.
        BlockPos.betweenClosed(found.lot().origin().x(), found.lot().origin().y() + 1, found.lot().origin().z(), found.lot().maxX(),
                found.lot().origin().y() + hall.blueprint().height(), found.lot().maxZ()).forEach(at -> {
                    if (!Fittings.on(lot, at) && Fittings.isStation(level.getBlockState(at))) {
                        leftovers.add(at.toShortString() + " " + level.getBlockState(at).getBlock());
                    }
                });
        var wrong = new ArrayList<String>();
        for (var placement : manor.blueprint().placements()) {
            if (placement.state() == Placement.NO_STATE || !placement.kind().builds()) {
                continue;
            }
            var at = pos(Orientation.place(lot, manor.blueprint(), rotation, placement));
            var wanted = manor.palette().get(placement.state());
            if (!level.getBlockState(at).is(wanted.getBlock())) {
                wrong.add(at.toShortString() + " wants " + wanted.getBlock() + " has " + level.getBlockState(at).getBlock());
            }
        }
        cleanUp(helper, village, works, lot);

        helper.assertTrue(stations >= 3, "the hall was furnished with its workstations: " + stations);
        helper.assertTrue(cleared, "a workstation where the manor puts a wall is taken out of its way: " + inTheWay);
        helper.assertTrue(replaces && lot.building().equals(VillageLevel.MANOR),
                "the manor takes the hall's place, as an improvement of it: " + lot + ", replaces " + replaces);
        helper.assertTrue(leftovers.isEmpty(), leftovers.size() + " blocks of the old hall are left standing round the manor: "
                + leftovers.stream().limit(8).toList());
        // The bell the village moved in may stand where the manor would put a block: it moves into the manor.
        helper.assertTrue(wrong.size() <= 1, wrong.size() + " blocks of the manor are not as planned: "
                + wrong.stream().limit(8).toList());
        helper.succeed();
    }

    /**
     * The playtest: the manor rose on a lot of its own and the old hall came down
     * ({@code GrowthProgram#retireOldSeat}), but what the village had put in the hall besides its
     * blueprint (the bell moved in, the warehouse chest, the workstations of its trades) and what
     * hung on its walls stood on: the lot was free in the plan and taken in the world, and nothing
     * was ever built there again. Taken down, nothing of the hall is left above its floor, its
     * material is back in stock, and its ground is free for the next building.
     */
    static void aGeneratedHallTakenDownLeavesItsGroundFree(GameTestHelper helper) {
        var level = helper.getLevel();
        clear(helper);
        var recipe = FoundingHall.recipe(Landscape.PLAINS, 42).orElseThrow().id();
        var origin = helper.absolutePos(ORIGIN);
        var piece = FoundingHallPiece.planned(recipe, origin, 1);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.reach(), new ChunkPos(origin), origin);
        var box = piece.getBoundingBox();
        level.getEntitiesOfClass(Actor.class, new AABB(box.minX() - 2, box.minY(), box.minZ() - 2, box.maxX() + 3,
                box.maxY() + 3, box.maxZ() + 3), Actor::townsfolk).forEach(Entity::discard);
        var bell = piece.bell().orElseThrow();
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(bell), Landscape.PLAINS),
                "Ruína Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var found = GeneratedHall.adopt(level, village, piece);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        works.finished(village.id(), found.lot(), found.blueprint(), found.rotation());
        TownHall.furnish(level, village, found.lot());
        // Its seat moved on (to the manor raised elsewhere): the bell rings there now, the old hall is just a building.
        var elsewhere = helper.absolutePos(new BlockPos(2, 1, 2));
        helper.getLevel().setBlockAndUpdate(elsewhere, Blocks.BELL.defaultBlockState());
        village.relocate(new Position(elsewhere.getX(), elsewhere.getY(), elsewhere.getZ()));
        village.updateHomes(village.population() + 8);
        long stock = village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();

        var dimension = dimension(helper);
        var outcome = dimension.demolish(village, found.lot(), false);
        var site = village.construction();
        if (outcome.filter(Outcome.STARTED::equals).isEmpty() || site.isEmpty()) {
            cleanUp(helper, village, works, found.lot());
            helper.fail("the village should take its old hall down: " + outcome);
            return;
        }
        dimension.physicalWork().finishNow(village);
        long after = village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();
        var lot = found.lot();
        var left = new java.util.TreeMap<String, Integer>();
        BlockPos.betweenClosed(lot.origin().x(), lot.origin().y() + 1, lot.origin().z(), lot.maxX(), lot.origin().y() + SKY,
                lot.maxZ()).forEach(at -> {
                    var state = level.getBlockState(at);
                    if (!state.isAir()) {
                        left.merge(state.getBlock().toString(), 1, Integer::sum);
                    }
                });
        var terrain = new com.devscafe.citymustgrow.common.planning.LevelTerrain(level);
        int blocked = 0;
        for (int x = lot.origin().x(); x <= lot.maxX(); x++) {
            for (int z = lot.origin().z(); z <= lot.maxZ(); z++) {
                var surface = terrain.column(x, z).surface();
                if (surface != com.devscafe.citymustgrow.core.planning.Terrain.Surface.BUILDABLE) {
                    blocked++;
                }
            }
        }
        boolean free = !village.plan().lots().contains(lot) && village.construction().isEmpty();
        cleanUp(helper, village, works, lot);

        helper.assertTrue(free, "the old hall's lot is the village's no more");
        helper.assertTrue(left.isEmpty(), "nothing of the old hall is left above its floor: " + left);
        helper.assertTrue(blocked == 0, blocked + " columns of the old hall's ground are not free ground again");
        helper.assertTrue(after > stock, "what it was made of goes back to the stock: " + stock + " -> " + after);
        helper.succeed();
    }

    /** Grass at the area's floor and nothing above it, its ceiling taken away so a manor fits. */
    private static void clear(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(SIZE, SKY, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(SIZE, 0, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static void cleanUp(GameTestHelper helper, Village village, WorksSavedData works, Lot lot) {
        villages(helper).remove(village.id());
        works.forget(village.id(), lot);
        clear(helper);
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(SIZE, ROOF, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.BARRIER));
    }

    private static com.devscafe.citymustgrow.common.server.DimensionRuntime dimension(GameTestHelper helper) {
        return com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(helper.getLevel().dimension()).orElseThrow();
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }
}
