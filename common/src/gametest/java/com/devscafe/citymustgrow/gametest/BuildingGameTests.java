package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.BuildersTableBlocks;
import com.devscafe.citymustgrow.common.building.BuildingInspection;
import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.LevelFootpaths;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.building.LevelRepairs;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.planning.LevelTerrain;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.Outcome;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * A village builds a vanilla plains house: it pays the materials from its stock, reserves a lot,
 * and a villager raises the house block by block until it matches the template exactly.
 */
final class BuildingGameTests {

    private static final ResourceId HOUSE = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    /** The barrier roof sits right above the 12-high build_area structure. */
    private static final int ROOF = 12;
    /** Small radius so the lot stays inside the 24x24 test area. */
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(8, 3, 1, 2, 1);

    private BuildingGameTests() {
    }

    static void villagersBuildAVanillaHouse(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var server = helper.getLevel().getServer();
        var blueprints = new TemplateBlueprints(server);
        var house = blueprints.find(HOUSE).orElseThrow(() -> helper.assertionException(Component.literal("no " + HOUSE)));
        var materials = ContentLoader.load(server.getResourceManager(), 2, problem -> { }).materials();
        var cost = materials.costOf(house.blueprint().bill());

        var village = foundVillage(helper);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 60);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 60);
        village.stockpile().deposit(ResourceId.parse("coal"), 4);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, house.blueprint(), new LevelTerrain(helper.getLevel()));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "construction should start, got " + outcome
                + " for cost " + cost);
        Construction site = village.construction().orElseThrow();
        var builder = GameTestSupport.townsfolk(helper, CENTER.east());
        var started = new AtomicReference<>(site);

        helper.succeedWhen(() -> {
            helper.assertTrue(village.construction().isEmpty(), "the house should be finished");
            var wrong = house.blueprint().placements().stream()
                    .filter(placement -> placement.kind().builds())
                    .map(placement -> {
                        var at = Orientation.place(started.get().lot(), house.blueprint(), started.get().rotation(), placement);
                        var pos = new BlockPos(at.x(), at.y(), at.z());
                        var expected = LevelConstruction.turned(house.palette().get(placement.state()), started.get().rotation());
                        var actual = helper.getLevel().getBlockState(pos);
                        return sameBuild(actual, expected) ? null : pos.toShortString() + " " + expected + " but " + actual;
                    })
                    .filter(Objects::nonNull)
                    .toList();
            helper.assertTrue(wrong.isEmpty(), wrong.size() + " blocks of the house differ from the template: "
                    + wrong.stream().limit(4).toList());
            villages(helper).remove(village.id());
            builder.discard();
        });
    }

    /**
     * R3.12: blocks an attack took from a house the village built are seen against its template,
     * only they are paid for, and the builder puts them back; the house counts as built meanwhile.
     */
    static void aVillageRepairsWhatAnAttackTookFromAHouse(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var house = blueprints.find(HOUSE).orElseThrow();
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        var village = foundVillage(helper);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 80);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 80);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, house.blueprint(), new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the house should start, got " + outcome);
        var site = village.construction().orElseThrow();
        var world = new LevelConstruction(level, blueprints);
        buildAtOnce(village, house.blueprint(), world);
        service.finish(village);
        var repairs = new LevelRepairs(level, villages(helper), blueprints, () -> service, id -> false);
        repairs.works().finished(village.id(), site.lot(), house.blueprint().id(), site.rotation());
        helper.assertTrue(repairs.inspect(village).isEmpty(), "a whole house is not damaged");

        // A creeper took three blocks of its walls.
        var blown = house.blueprint().placements().stream()
                .filter(placement -> placement.kind().builds())
                .filter(placement -> house.blueprint().items().containsKey(placement.state()))
                .filter(placement -> house.palette().get(placement.state()).is(net.minecraft.tags.BlockTags.PLANKS)
                        || house.palette().get(placement.state()).is(Blocks.COBBLESTONE))
                .limit(3)
                .map(placement -> Orientation.place(site.lot(), house.blueprint(), site.rotation(), placement))
                .map(at -> new BlockPos(at.x(), at.y(), at.z()))
                .toList();
        helper.assertTrue(blown.size() == 3, "the house should have planks or cobblestone to lose");
        var before = blown.stream().map(level::getBlockState).toList();
        blown.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
        // What stood on them (a door, a torch) may fall with them, as in a real blast.
        var damage = repairs.inspect(village);
        var missing = damage.stream().flatMap(found -> found.missing().stream())
                .map(placement -> Orientation.place(site.lot(), house.blueprint(), site.rotation(), placement))
                .map(at -> new BlockPos(at.x(), at.y(), at.z()))
                .toList();
        helper.assertTrue(damage.size() == 1 && missing.containsAll(blown),
                "the three blocks should be missing, got " + missing.size() + ": " + missing.stream().limit(6).toList());

        long stockBefore = village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();
        helper.assertTrue(repairs.repairWorst(village).equals(Optional.of(ConstructionService.Outcome.STARTED)),
                "the repair should start");
        long paid = stockBefore - village.stockpile().snapshot().values().stream().mapToLong(Long::longValue).sum();
        long whole = materials.costOf(house.blueprint().bill()).values().stream().mapToLong(Long::longValue).sum();
        helper.assertTrue(paid > 0 && paid < whole / 4, "only the missing blocks should be paid for, paid " + paid);
        helper.assertTrue(village.construction().orElseThrow().repair() && village.underway().isEmpty()
                && village.plan().lots().contains(site.lot()), "the house stays built while it is repaired");

        buildAtOnce(village, house.blueprint(), world);
        service.finish(village);
        for (int i = 0; i < blown.size(); i++) {
            helper.assertTrue(level.getBlockState(blown.get(i)).equals(before.get(i)),
                    "the builder should put back " + before.get(i) + " at " + blown.get(i).toShortString());
        }
        helper.assertTrue(repairs.inspect(village).isEmpty(), "nothing should be missing after the repair");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * Fase 6: a village builds a house the structure generator designed, and all that is kept of it
     * is its blueprint's id, which is its recipe. That is enough to raise the very same blueprint
     * again (as a server does after a restart), to stand the house as its plan says (a villager finds
     * its way from the door to the bed), to see what an attack took and to put it back.
     */
    static void aVillageBuildsAndRepairsAGeneratedHouse(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = foundVillage(helper);
        var recipe = Structures.design(Brief.sized(HouseGenerator.TYPE, 1, 7, 7, Palettes.DEFAULT, Storage.BASE / 2, 11L))
                .orElseThrow(() -> helper.assertionException(Component.literal("no house was designed")));
        var colour = Look.colourOf(village);
        var id = new Look(Look.NO_STYLE, colour).on(recipe.id());
        var blueprints = new TemplateBlueprints(level.getServer());
        var house = blueprints.find(id).orElseThrow(() -> helper.assertionException(Component.literal("no " + id)));
        var again = new TemplateBlueprints(level.getServer()).find(id).orElseThrow();
        helper.assertTrue(again.blueprint().equals(house.blueprint()) && again.palette().equals(house.palette()),
                "the same id should give the same blueprint to another reader");
        helper.assertTrue(house.palette().stream().anyMatch(state -> state.getBlock() instanceof BedBlock
                        && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().equals(colour + "_bed")),
                "the bed should be in the village's colour, " + colour);

        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 80);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 80);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, ResourceId.of("citymustgrow", "house"), house.blueprint(), new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the generated house should start, got " + outcome
                + " for cost " + materials.costOf(house.blueprint().bill()));
        var site = village.construction().orElseThrow();
        helper.assertTrue(site.blueprint().equals(id), "the work is known by the recipe's id");
        var world = new LevelConstruction(level, blueprints);
        buildAtOnce(village, house.blueprint(), world);
        service.finish(village);

        var wrong = house.blueprint().placements().stream()
                .filter(placement -> placement.kind().builds())
                .map(placement -> {
                    var pos = blockAt(site, house.blueprint(), placement.x(), placement.y(), placement.z());
                    var expected = LevelConstruction.turned(house.palette().get(placement.state()), site.rotation());
                    var actual = level.getBlockState(pos);
                    return sameBuild(actual, expected) ? null : pos.toShortString() + " " + expected + " but " + actual;
                })
                .filter(Objects::nonNull)
                .toList();
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " blocks of the house differ from its plan: "
                + wrong.stream().limit(4).toList());
        var report = BuildingInspection.inspect(level, house, site.lot(), site.rotation());
        helper.assertTrue(report.sound() && report.door().isPresent(),
                "the builder's look at the house should find it whole, found " + report.problems());

        // The plan says who comes from the land reaches the bed: the game's own villager agrees. It stands
        // on the land before the door, and is never let loose in the world: only its way is asked for.
        var plan = ((Outcome.Built) Structures.generate(recipe)).plan();
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        var bed = plan.anchors(Anchor.Kind.BED).getFirst();
        var land = blockAt(site, house.blueprint(), door.x() + door.facing().dx(), 1, door.z() + door.facing().dz());
        var bedFoot = blockAt(site, house.blueprint(), bed.x(), 1, bed.z());
        helper.assertTrue(level.getBlockState(bedFoot).getBlock() instanceof BedBlock, "the bed should be where the plan has it");
        helper.assertTrue(level.getBlockState(land).isAir() && level.getBlockState(land.below()).is(Blocks.GRASS_BLOCK),
                "the door should open onto the land, at " + land.toShortString() + ": " + level.getBlockState(land)
                        + " over " + level.getBlockState(land.below()));
        var villager = GameTestSupport.unplacedTownsfolk(level);
        villager.snapTo(land.getX() + 0.5, land.getY(), land.getZ() + 0.5);
        villager.setOnGround(true);
        var path = villager.getNavigation().createPath(bedFoot, 1);
        helper.assertTrue(path != null && path.canReach(), "a villager on the land before the door should find its way to"
                + " the bed, got " + (path == null ? "no path" : "a path ending at " + path.getEndNode()) + " for the bed at "
                + bedFoot.toShortString() + " in\n" + plan.grid().render());

        var repairs = new LevelRepairs(level, villages(helper), blueprints, () -> service, unused -> false);
        repairs.works().finished(village.id(), site.lot(), id, site.rotation());
        helper.assertTrue(repairs.inspect(village).isEmpty(), "a whole house is not damaged");
        var blown = house.blueprint().placements().stream()
                .filter(placement -> placement.kind() == Placement.Kind.SOLID && placement.y() >= 1)
                .filter(placement -> house.palette().get(placement.state()).is(net.minecraft.tags.BlockTags.PLANKS))
                .limit(3)
                .map(placement -> blockAt(site, house.blueprint(), placement.x(), placement.y(), placement.z()))
                .toList();
        var before = blown.stream().map(level::getBlockState).toList();

        blown.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
        var missing = repairs.inspect(village).stream().flatMap(found -> found.missing().stream())
                .map(placement -> blockAt(site, house.blueprint(), placement.x(), placement.y(), placement.z()))
                .toList();
        helper.assertTrue(blown.size() == 3 && missing.containsAll(blown), "the three planks should be missing, got " + missing);
        helper.assertTrue(repairs.repairWorst(village).equals(Optional.of(ConstructionService.Outcome.STARTED)),
                "the repair should start");
        buildAtOnce(village, house.blueprint(), world);
        service.finish(village);
        for (int i = 0; i < blown.size(); i++) {
            helper.assertTrue(level.getBlockState(blown.get(i)).equals(before.get(i)),
                    "the builder should put back " + before.get(i) + " at " + blown.get(i).toShortString());
        }
        helper.assertTrue(repairs.inspect(village).isEmpty(), "nothing should be missing after the repair");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * A village builds a fletcher's workshop the generator designed: its fletching table stands where
     * the plan has it, and a jobless villager by its door takes the fletcher's trade there, as at a
     * vanilla village's fletcher house. A builder's workshop is drawn round the builder's table.
     */
    static void aVillageBuildsAWorkshopWhereAVillagerTakesItsTrade(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = foundVillage(helper);
        var blueprints = new TemplateBlueprints(level.getServer());
        var builders = Structures.design(Brief.sized("builders_workshop", 1, 10, 13, Palettes.DEFAULT, Storage.BASE / 2, 3L))
                .flatMap(found -> blueprints.find(found.id()))
                .orElseThrow(() -> helper.assertionException(Component.literal("no builder's workshop was designed")));
        helper.assertTrue(builders.palette().stream().anyMatch(state -> state.is(BuildersTableBlocks.block())),
                "the builder's workshop is drawn round the builder's table");

        var recipe = Structures.design(Brief.sized("fletcher", 1, 10, 13, Palettes.DEFAULT, Storage.BASE / 2, 5L))
                .orElseThrow(() -> helper.assertionException(Component.literal("no fletcher's workshop was designed")));
        var id = new Look(Look.NO_STYLE, Look.colourOf(village)).on(recipe.id());
        var workshop = blueprints.find(id).orElseThrow(() -> helper.assertionException(Component.literal("no " + id)));
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 120);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 120);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, ResourceId.of("citymustgrow", "fletcher"), workshop.blueprint(), new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the workshop should start, got " + outcome
                + " for cost " + materials.costOf(workshop.blueprint().bill()));
        var site = village.construction().orElseThrow();
        buildAtOnce(village, workshop.blueprint(), new LevelConstruction(level, blueprints));
        service.finish(village);

        var plan = ((Outcome.Built) Structures.generate(recipe)).plan();
        var station = plan.anchors(Anchor.Kind.WORKSTATION).getFirst();
        var table = blockAt(site, workshop.blueprint(), station.x(), station.y(), station.z());
        helper.assertTrue(level.getBlockState(table).is(Blocks.FLETCHING_TABLE),
                "the fletching table should be where the plan has it, at " + table.toShortString() + ": " + level.getBlockState(table));
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        var land = blockAt(site, workshop.blueprint(), door.x() + door.facing().dx(), 1, door.z() + door.facing().dz());
        var villager = GameTestSupport.unplacedTownsfolk(level);
        villager.snapTo(land.getX() + 0.5, land.getY(), land.getZ() + 0.5);
        level.addFreshEntity(villager);
        var lot = site.lot();

        helper.succeedWhen(() -> {
            helper.assertTrue(villager.getVillagerData().profession().is(net.minecraft.world.entity.npc.villager.VillagerProfession.FLETCHER),
                    "the villager should take the fletcher's trade at the workshop, is " + villager.getVillagerData().profession());
            // What the workshop leaves (its bed, its table: points of interest) would change the tests around it.
            villager.discard();
            BlockPos.betweenClosed(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()),
                            new BlockPos(lot.maxX(), lot.origin().y() + ROOF, lot.maxZ()))
                    .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
            villages(helper).remove(village.id());
        });
    }

    /**
     * The forge of the second grade, the weaponsmith's, is built with every station a weapon is made
     * at (decision forja-e-armas §5): the fire, the smith's anvil, the tub, the wheel and the bench,
     * none of them a job site; its job sites are still the toolsmith's table and the weaponsmith's
     * grindstone, one each, and from the grindstone a smith finds the whole shop.
     */
    static void aForgeOfTheSecondGradeIsBuiltWithTheStationsAWeaponIsMadeAt(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = foundVillage(helper);
        var blueprints = new TemplateBlueprints(level.getServer());
        var recipe = java.util.stream.LongStream.range(1, 12).boxed()
                .flatMap(seed -> Structures.design(new Brief("forge", 2, 1, 10, 10, 13, 13, Palettes.DEFAULT, Storage.BASE / 2, seed)).stream())
                .findFirst().orElseThrow(() -> helper.assertionException(Component.literal("no forge was designed")));
        var id = new Look(Look.NO_STYLE, Look.colourOf(village)).on(recipe.id());
        var workshop = blueprints.find(id).orElseThrow(() -> helper.assertionException(Component.literal("no " + id)));
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 200);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 200);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, ResourceId.of("citymustgrow", "forge_2"), workshop.blueprint(), new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the forge should start (its stations are priced), got " + outcome
                + " for cost " + materials.costOf(workshop.blueprint().bill()));
        var site = village.construction().orElseThrow();
        buildAtOnce(village, workshop.blueprint(), new LevelConstruction(level, blueprints));
        service.finish(village);

        var lot = site.lot();
        var counts = new java.util.HashMap<net.minecraft.world.level.block.Block, Integer>();
        BlockPos grindstone = null;
        for (var pos : BlockPos.betweenClosed(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()),
                new BlockPos(lot.maxX(), lot.origin().y() + ROOF, lot.maxZ()))) {
            var block = level.getBlockState(pos).getBlock();
            counts.merge(block, 1, Integer::sum);
            if (block == Blocks.GRINDSTONE) {
                grindstone = pos.immutable();
            }
        }
        boolean stations = true;
        for (var station : java.util.List.of(com.devscafe.citymustgrow.common.forge.Station.FORGE, com.devscafe.citymustgrow.common.forge.Station.ANVIL,
                com.devscafe.citymustgrow.common.forge.Station.QUENCH_TUB, com.devscafe.citymustgrow.common.forge.Station.GRINDSTONE,
                com.devscafe.citymustgrow.common.forge.Station.BENCH)) {
            stations &= counts.getOrDefault(station.block(), 0) == 1;
        }
        boolean jobSites = counts.getOrDefault(Blocks.GRINDSTONE, 0) == 1 && counts.getOrDefault(Blocks.SMITHING_TABLE, 0) == 1
                && java.util.List.of(Blocks.BLAST_FURNACE, Blocks.CAULDRON, Blocks.FLETCHING_TABLE, Blocks.SMOKER, Blocks.STONECUTTER,
                        Blocks.LOOM)
                .stream().noneMatch(counts::containsKey);
        boolean found = grindstone != null && com.devscafe.citymustgrow.common.smith.SmithWork.Shop.around(level, grindstone).whole();
        boolean fireKeepsAPiece = stations && grindstone != null && level.getBlockEntity(
                com.devscafe.citymustgrow.common.smith.SmithWork.Shop.around(level, grindstone).stations()
                        .get(com.devscafe.citymustgrow.common.forge.Station.FORGE))
                instanceof com.devscafe.citymustgrow.common.forge.StationBlockEntity;
        // What the workshop leaves (its bed, its job sites: points of interest) would change the tests around it.
        BlockPos.betweenClosed(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()),
                        new BlockPos(lot.maxX(), lot.origin().y() + ROOF, lot.maxZ()))
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
        villages(helper).remove(village.id());
        helper.assertTrue(stations, "the forge should hold one of each station a weapon is made at");
        helper.assertTrue(jobSites, "the forge's job sites should be the smithing table and the grindstone, one each, and no other trade's");
        helper.assertTrue(found, "a smith at the grindstone should find the whole shop");
        helper.assertTrue(fireKeepsAPiece, "the built fire should be a working station");
        helper.succeed();
    }

    /** Where a cell of the blueprint is in the world, on the work's lot and turned as it is. */
    /**
     * Sixth playtest: the houses the village of that playtest built (the very recipes in its log)
     * finished "with problems: [PATH]": the builder asked for the way to their door a second before
     * the village laid it. Each is built here as it was there (the same sizes and seeds, drawn by
     * the generator's version of today): looked over, it is sound; its door opens onto a way once
     * its footpath is laid, which is when that is asked.
     */
    static void theHousesOfThePlaytestOpenOntoAWayOnceTheirFootpathIsLaid(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = foundVillage(helper);
        var blueprints = new TemplateBlueprints(level.getServer());
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 400);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 400);
        village.stockpile().deposit(ResourceId.parse("coal"), 40);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var footpaths = new LevelFootpaths(level);
        var center = village.site().center();
        var findings = new java.util.ArrayList<String>();
        // The playtest's recipes, at the least a sloped roof's eaves now ask for (they were 6x5 and 5x7).
        for (var recipe : List.of("7x7/1f1b/oak/21aed04d8a0481bf", "8x7/1f1b/oak/a6a3f334e01d8d7f",
                "7x9/1f1b/oak/3bedb4a36a2cd6e9")) {
            var id = ResourceId.parse("citymustgrow:generated/house/v" + HouseGenerator.VERSION + "/" + recipe);
            var house = blueprints.find(id).orElseThrow(() -> helper.assertionException(Component.literal("no " + id)));
            var outcome = service.start(village, ResourceId.of("citymustgrow", "house"), house.blueprint(),
                    new LevelTerrain(level));
            if (outcome != ConstructionService.Outcome.STARTED) {
                findings.add(recipe + " did not start: " + outcome);
                continue;
            }
            var site = village.construction().orElseThrow();
            buildAtOnce(village, house.blueprint(), new LevelConstruction(level, blueprints));
            var finished = BuildingInspection.inspect(level, house, site.lot(), site.rotation());
            footpaths.connect(village, site.lot(), Optional.of(house.blueprint().front().rotated(site.rotation())));
            boolean way = finished.door().filter(door -> BuildingInspection.opensOntoAWay(level, door, site.lot(), center))
                    .isPresent();
            service.finish(village);
            if (!finished.sound() || !way) {
                findings.add(recipe + ": finished with " + finished.problems() + ", door " + finished.door()
                        .map(BlockPos::toShortString).orElse("none") + (way ? " on a way" : " on no way")
                        + ", lot " + site.lot() + " turned " + site.rotation());
            }
        }
        villages(helper).remove(village.id());
        // Nothing of the houses is left for the tests beside this one: three beds by a bell left on
        // another plot are a settlement, which the world then founds as a village of its own.
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, ROOF - 1, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        helper.assertTrue(findings.isEmpty(), "every house should be sound, and on a way once its footpath is laid: "
                + findings);
        helper.succeed();
    }

    /**
     * What furnishes a generated house (decision interiores) is built with it: the builder puts the
     * hearth's logs unlit before the chimney, the table's board, a chest and the rug, each standing
     * where the plan has it once the body is up, and the house is sound with them in it.
     */
    static void aHouseIsBuiltWithWhatFurnishesIt(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = foundVillage(helper);
        var blueprints = new TemplateBlueprints(level.getServer());
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        village.stockpile().deposit(ResourceId.parse("oak_log"), 400);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 400);
        village.stockpile().deposit(ResourceId.parse("coal"), 40);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var id = ResourceId.parse("citymustgrow:generated/house/v" + HouseGenerator.VERSION + "/7x9/1f1b/oak/3bedb4a36a2cd6e9");
        var house = blueprints.find(id).orElseThrow(() -> helper.assertionException(Component.literal("no " + id)));
        var outcome = service.start(village, ResourceId.of("citymustgrow", "house"), house.blueprint(), new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the house should start: " + outcome);
        var site = village.construction().orElseThrow();
        buildAtOnce(village, house.blueprint(), new LevelConstruction(level, blueprints));
        var finished = BuildingInspection.inspect(level, house, site.lot(), site.rotation());
        int hearths = 0;
        int boards = 0;
        int chests = 0;
        int rugs = 0;
        int afloat = 0;
        var lot = site.lot();
        for (var pos : BlockPos.betweenClosed(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()),
                new BlockPos(lot.maxX(), lot.origin().y() + ROOF, lot.maxZ()))) {
            var state = level.getBlockState(pos);
            boolean hearth = state.is(Blocks.CAMPFIRE) && !state.getValue(net.minecraft.world.level.block.CampfireBlock.LIT);
            boolean board = state.getBlock() instanceof net.minecraft.world.level.block.SlabBlock
                    && state.getValue(net.minecraft.world.level.block.SlabBlock.TYPE)
                    == net.minecraft.world.level.block.state.properties.SlabType.TOP
                    && level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.below()).is(Blocks.OAK_PLANKS);
            boolean chest = state.is(Blocks.CHEST);
            boolean rug = state.is(net.minecraft.tags.BlockTags.WOOL_CARPETS);
            hearths += hearth ? 1 : 0;
            boards += board ? 1 : 0;
            chests += chest ? 1 : 0;
            rugs += rug ? 1 : 0;
            // Each stands on the floor's boards, and stays there (a rug with nothing under it would pop off).
            afloat += (hearth || chest || rug) && !level.getBlockState(pos.below()).is(Blocks.OAK_PLANKS) ? 1 : 0;
        }
        int lit = 0;
        for (var pos : BlockPos.betweenClosed(new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z()),
                new BlockPos(lot.maxX(), lot.origin().y() + ROOF, lot.maxZ()))) {
            lit += level.getBlockState(pos).is(Blocks.FIRE) ? 1 : 0;
        }
        boolean sound = finished.sound();
        var problems = String.valueOf(finished.problems());
        service.finish(village);
        villages(helper).remove(village.id());
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, ROOF - 1, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        helper.assertTrue(sound, "a furnished house should be sound when it is finished: " + problems);
        helper.assertTrue(hearths == 1 && boards >= 1 && chests >= 1 && rugs >= 2 && afloat == 0 && lit == 0,
                "the house should stand with its hearth unlit, a table, a chest and a rug, all on its floor: hearths " + hearths
                        + ", boards " + boards + ", chests " + chests + ", rug cells " + rugs + ", afloat " + afloat + ", fire " + lit);
        helper.succeed();
    }

    /**
     * Sixth playtest: a farm was found "with problems: [ROOF]" the moment it was finished, and the
     * village went on to repair it to no end. Somebody had fallen on its farmland: it was dirt
     * again and its wheat had popped off, and the repair put wheat back on the dirt. A farm just
     * built is sound; a trodden patch is found for what it is, and the repair tills it before it sows.
     */
    static void aTroddenFieldIsFoundAndPutRight(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = foundVillage(helper);
        var blueprints = new TemplateBlueprints(level.getServer());
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        var farm = blueprints.find(ResourceId.parse("village/plains/houses/plains_small_farm_1")).orElseThrow();
        for (var item : List.of("oak_log", "cobblestone", "coal", "wheat_seeds", "dirt", "wheat", "stick", "string")) {
            village.stockpile().deposit(ResourceId.parse(item), 200);
        }
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        var outcome = service.start(village, ResourceId.of("citymustgrow", "farm"), farm.blueprint(), new LevelTerrain(level));
        helper.assertTrue(outcome == ConstructionService.Outcome.STARTED, "the farm should start, got " + outcome
                + " for cost " + materials.costOf(farm.blueprint().bill()));
        var site = village.construction().orElseThrow();
        var world = new LevelConstruction(level, blueprints);
        buildAtOnce(village, farm.blueprint(), world);
        service.finish(village);
        var repairs = new LevelRepairs(level, villages(helper), blueprints, () -> service, unused -> false);
        repairs.works().finished(village.id(), site.lot(), farm.blueprint().id(), site.rotation());
        var built = BuildingInspection.inspect(level, farm, site.lot(), site.rotation());
        int damaged = repairs.inspect(village).size();
        if (!built.sound() || damaged != 0) {
            villages(helper).remove(village.id());
        }
        helper.assertTrue(built.sound() && damaged == 0, "a farm just built is sound, found " + built.problems() + " and "
                + damaged + " to repair");

        // Somebody falls on a patch under its wheat, as FarmBlock#fallOn has it.
        var patch = farm.blueprint().placements().stream()
                .filter(placement -> farm.palette().get(placement.state()).getBlock() instanceof FarmBlock)
                .map(placement -> blockAt(site, farm.blueprint(), placement.x(), placement.y(), placement.z()))
                .filter(pos -> level.getBlockState(pos.above()).getBlock() instanceof CropBlock)
                .findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("the farm should have wheat on farmland")));
        FarmBlock.turnToDirt(null, level.getBlockState(patch), level, patch);
        boolean popped = level.getBlockState(patch).is(Blocks.DIRT) && level.getBlockState(patch.above()).isAir();
        var trodden = BuildingInspection.inspect(level, farm, site.lot(), site.rotation());
        var missing = repairs.inspect(village).stream().flatMap(found -> found.missing().stream())
                .map(placement -> blockAt(site, farm.blueprint(), placement.x(), placement.y(), placement.z()))
                .toList();
        if (!popped || !trodden.problems().equals(java.util.Set.of(BuildingInspection.Problem.FIELD))
                || !missing.equals(List.of(patch, patch.above()))) {
            villages(helper).remove(village.id());
        }
        helper.assertTrue(popped, "trodden farmland is dirt and its wheat pops off, got " + level.getBlockState(patch)
                + " under " + level.getBlockState(patch.above()));
        helper.assertTrue(trodden.problems().equals(java.util.Set.of(BuildingInspection.Problem.FIELD)) && trodden.missingBlocks(),
                "the trodden patch is the field's damage, not the roof's: " + trodden.problems());
        helper.assertTrue(missing.equals(List.of(patch, patch.above())), "the farmland, then its wheat, are to be put"
                + " back at " + patch.toShortString() + ", got " + missing);

        var started = repairs.repairWorst(village);
        if (started.equals(Optional.of(ConstructionService.Outcome.STARTED))) {
            buildAtOnce(village, farm.blueprint(), world);
            service.finish(village);
        }
        var repaired = BuildingInspection.inspect(level, farm, site.lot(), site.rotation());
        var after = level.getBlockState(patch).getBlock() + " under " + level.getBlockState(patch.above()).getBlock();
        boolean whole = level.getBlockState(patch).getBlock() instanceof FarmBlock
                && level.getBlockState(patch.above()).getBlock() instanceof CropBlock;
        int left = repairs.inspect(village).size();
        villages(helper).remove(village.id());
        // Nothing of the farm is left for the tests beside this one: its composter is a job a villager
        // of theirs would take, and its wheat a field theirs would work.
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, 3, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        helper.assertTrue(started.equals(Optional.of(ConstructionService.Outcome.STARTED)), "the repair should start, got "
                + started);
        helper.assertTrue(whole, "the patch should be farmland under wheat again, got " + after);
        helper.assertTrue(repaired.sound() && left == 0, "nothing should be left to repair, found " + repaired.problems()
                + " and " + left + " to repair");
        helper.succeed();
    }

    private static BlockPos blockAt(Construction site, com.devscafe.citymustgrow.core.building.Blueprint blueprint, int x,
                                    int y, int z) {
        var at = Orientation.place(site.lot(), blueprint, site.rotation(), new Placement(x, y, z, Placement.NO_STATE,
                Placement.Kind.AIR));
        return new BlockPos(at.x(), at.y(), at.z());
    }

    /** R1.9: a wild tree standing on the lot is cleared whole by the builder, not built round. */
    static void aBuilderClearsAWildTreeFromItsLot(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var blueprints = new TemplateBlueprints(level.getServer());
        var house = blueprints.find(HOUSE).orElseThrow();
        var materials = ContentLoader.load(level.getServer().getResourceManager(), 2, problem -> { }).materials();
        var village = foundVillage(helper);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 80);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 80);
        village.stockpile().deposit(ResourceId.parse("coal"), 8);
        var service = new ConstructionService(villages(helper), new LotPlanner(SETTINGS), materials, new LevelItemGroups());
        helper.assertTrue(service.start(village, house.blueprint(), new LevelTerrain(level)) == ConstructionService.Outcome.STARTED,
                "the house should start");
        var site = village.construction().orElseThrow();
        var inside = house.blueprint().placements().stream()
                .filter(placement -> placement.kind() == Placement.Kind.AIR)
                .map(placement -> Orientation.place(site.lot(), house.blueprint(), site.rotation(), placement))
                .map(at -> new BlockPos(at.x(), at.y(), at.z()))
                .min(java.util.Comparator.comparingInt((BlockPos pos) -> pos.getY()).thenComparing(java.util.Comparator.<BlockPos>naturalOrder()))
                .orElseThrow();
        var trunk = java.util.stream.IntStream.range(0, 12).mapToObj(inside::above).toList();
        trunk.forEach(log -> level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
        var leaves = Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, false)
                .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1);
        var top = trunk.getLast();
        List.of(top.above(), top.north(), top.south(), top.east(), top.west())
                .forEach(pos -> level.setBlock(pos, leaves, net.minecraft.world.level.block.Block.UPDATE_CLIENTS));

        buildAtOnce(village, house.blueprint(), new LevelConstruction(level, blueprints));

        var left = trunk.stream().filter(log -> level.getBlockState(log).is(Blocks.OAK_LOG)).toList();
        helper.assertTrue(!level.getBlockState(inside).is(Blocks.OAK_LOG) && !level.getBlockState(top).is(Blocks.OAK_LOG),
                "the tree in the house and above it should be gone, logs left at " + left);
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /** Runs the village's work to its end with a builder standing on the lot. */
    private static void buildAtOnce(Village village, com.devscafe.citymustgrow.core.building.Blueprint blueprint,
                                    LevelConstruction world) {
        var construction = village.construction().orElseThrow();
        var body = new com.devscafe.citymustgrow.core.work.WorkerBody() {
            @Override
            public com.devscafe.citymustgrow.core.village.Position position() {
                return construction.lot().origin();
            }

            @Override
            public void walkTo(com.devscafe.citymustgrow.core.village.Position target) {
            }

            @Override
            public boolean isNear(com.devscafe.citymustgrow.core.village.Position target, double distance) {
                return true;
            }
        };
        var task = new com.devscafe.citymustgrow.core.building.BuilderTask(construction, blueprint, world, body, () -> { },
                () -> { });
        for (int i = 0; i < 50_000 && !task.finished(); i++) {
            task.step();
        }
    }

    /** Live properties villagers and redstone change on their own (doors opened, beds slept in). */
    private static final List<Property<?>> LIVE = List.of(BlockStateProperties.OPEN, BlockStateProperties.POWERED,
            BlockStateProperties.OCCUPIED);

    private static boolean sameBuild(BlockState actual, BlockState expected) {
        return actual.getBlock() == expected.getBlock() && actual.getProperties().stream()
                .filter(property -> !LIVE.contains(property))
                .allMatch(property -> actual.getValue(property).equals(expected.getValue(property)));
    }

    /** Placement rules, one block each: turning, never overwriting builds, clearing, filling. */
    static void constructionTurnsBlocksAndRespectsBuilds(GameTestHelper helper) {
        var level = helper.getLevel();
        var house = new TemplateBlueprints(level.getServer()).find(HOUSE).orElseThrow();
        var blueprint = house.blueprint();
        var world = new LevelConstruction(level, new TemplateBlueprints(level.getServer()));
        var stairs = blueprint.placements().stream()
                .filter(placement -> house.palette().get(placement.state()).is(Blocks.OAK_STAIRS))
                .filter(placement -> house.palette().get(placement.state()).getValue(StairBlock.FACING) == Direction.EAST)
                .findFirst().orElseThrow();
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(7, 0, 0))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));

        // A quarter turn clockwise turns east-facing stairs to face south.
        var turned = helper.absolutePos(new BlockPos(1, 1, 0));
        expect(helper, world.place(position(turned), blueprint, stairs, 1), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(turned).getValue(StairBlock.FACING) == Direction.SOUTH,
                "stairs should turn with the building, got " + level.getBlockState(turned));
        expect(helper, world.place(position(turned), blueprint, stairs, 1), ConstructionWorld.Result.UNCHANGED);

        // Someone else's planks are never replaced nor cleared.
        var built = helper.absolutePos(new BlockPos(3, 1, 0));
        level.setBlockAndUpdate(built, Blocks.OAK_PLANKS.defaultBlockState());
        expect(helper, world.place(position(built), blueprint, stairs, 0), ConstructionWorld.Result.SKIPPED);
        expect(helper, world.place(position(built), blueprint, air(), 0), ConstructionWorld.Result.SKIPPED);
        helper.assertTrue(level.getBlockState(built).is(Blocks.OAK_PLANKS), "a build in the way must stay");

        // Natural ground and plants are cleared; holes under the lot are filled with soil.
        var grass = helper.absolutePos(new BlockPos(5, 0, 0));
        expect(helper, world.place(position(grass), blueprint, air(), 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(grass).isAir(), "natural ground should be cleared");
        expect(helper, world.place(position(grass), blueprint, fill(), 0), ConstructionWorld.Result.PLACED);
        helper.assertTrue(level.getBlockState(grass).is(Blocks.DIRT), "a hole should be filled with dirt");
        helper.succeed();
    }

    /**
     * A finished house gets a footpath from its door to the plaza, round the shed in the way and
     * never through it; a house whose door opens onto the plaza needs none.
     */
    static void aFinishedHouseGetsAFootpathToThePlaza(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var village = foundVillage(helper);
        var house = lot(helper, ResourceId.parse("house"), new BlockPos(2, 0, 2), 5, 5);
        var shed = lot(helper, ResourceId.parse("shed"), new BlockPos(2, 0, 9), 9, 2);
        village.plan().add(house);
        village.plan().add(shed);
        helper.setBlock(new BlockPos(4, 1, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(4, 2, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        int laid = new LevelFootpaths(helper.getLevel()).connect(village, house, Optional.empty());

        helper.assertTrue(laid >= 5, "the house should get a footpath, laid " + laid);
        helper.assertBlockPresent(Blocks.DIRT_PATH, new BlockPos(4, 0, 7));
        BlockPos.betweenClosed(new BlockPos(2, 0, 9), new BlockPos(10, 0, 10)).forEach(pos ->
                helper.assertTrue(!helper.getBlockState(pos).is(Blocks.DIRT_PATH), "the path must go round the shed: " + pos));
        var plaza = lot(helper, ResourceId.parse("stall"), new BlockPos(9, 0, 12), 2, 2);
        helper.assertTrue(new LevelFootpaths(helper.getLevel()).connect(village, plaza, Optional.empty()) == 0,
                "a stall on the plaza needs no footpath");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * Playtest 2026-12-17: a house in a pit, its doorway shut by a tree, had no way out. The builder
     * fells the tree, grades a ramp up the pit's side, and the house can then be walked out of to
     * the plaza without digging anything more.
     */
    static void aFootpathFellsTheTreeAndRampsOutOfThePit(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 3, 23)).forEach(pos -> {
            boolean pit = pos.getX() >= 1 && pos.getX() <= 9 && pos.getZ() >= 1 && pos.getZ() <= 10;
            var block = pos.getY() == 0 ? Blocks.GRASS_BLOCK : pit ? Blocks.AIR : pos.getY() == 3 ? Blocks.GRASS_BLOCK : Blocks.DIRT;
            helper.setBlock(pos.immutable(), block);
        });
        var village = foundVillage(helper);
        var house = lot(helper, ResourceId.parse("house"), new BlockPos(2, 0, 2), 5, 5);
        village.plan().add(house);
        helper.setBlock(new BlockPos(4, 1, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(4, 2, 6), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // A wild oak right outside the door.
        for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(4, y, 7), Blocks.OAK_LOG);
        }
        BlockPos.betweenClosed(new BlockPos(3, 4, 7), new BlockPos(5, 5, 9)).forEach(pos -> {
            if (helper.getBlockState(pos).isAir()) {
                helper.setBlock(pos.immutable(), Blocks.OAK_LEAVES);
            }
        });
        var footpaths = new LevelFootpaths(helper.getLevel());

        int laid = footpaths.connect(village, house, Optional.empty());

        helper.assertTrue(laid > 0, "the house in the pit should get a footpath");
        for (int y = 1; y <= 4; y++) {
            helper.assertTrue(!helper.getBlockState(new BlockPos(4, y, 7)).is(BlockTags.LOGS), "the tree in the doorway should be felled");
        }
        // Walked as it now is, digging nothing and felling nothing, the door reaches the plaza itself.
        var asItIs = footpaths.ground();
        var walkOnly = new com.devscafe.citymustgrow.core.planning.Footpaths.Ground() {
            @Override
            public java.util.OptionalInt height(int x, int z) {
                return asItIs.height(x, z);
            }

            @Override
            public boolean isPath(int x, int z) {
                return false;
            }
        };
        var door = position(helper.absolutePos(new BlockPos(4, 0, 7)));
        var walk = com.devscafe.citymustgrow.core.planning.Footpaths.plan(door, door.y(), village.site().center(),
                LevelFootpaths.PLAZA_RADIUS, List.of(house), walkOnly);
        helper.assertTrue(!walk.isEmpty(), "the house should be walked out of, up the ramp, to the plaza");
        helper.assertTrue(walk.getFirst().y() == door.y(), "the walk should leave the door at its floor: " + walk.getFirst());
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * Decision forma-das-vilas §3: the avenue a building fronts is laid out to it, three wide from the
     * edge of the village's heart, before the building's own path, which then joins it; a building
     * that fronts none, and a village with no avenues, get their footpath alone.
     */
    static void aBuildingThatFrontsAnAvenueHasItLaidOutToIt(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ARENA_ROOF, 0), new BlockPos(47, ARENA_ROOF, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var bell = helper.absolutePos(new BlockPos(24, 1, 24));
        var center = SettlementScanner.position(bell);
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes("avenue-laid".getBytes())), VillageSite.at(center, Landscape.PLAINS),
                "Avenida Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        int floor = bell.getY() - 1;
        // One avenue, due east in the world; a house four columns south of its line, fourteen blocks out; another behind the square.
        var east = com.devscafe.citymustgrow.core.planning.Avenues.at(center, 0);
        var house = new Lot(ResourceId.parse("house"), new Position(center.x() + 14, floor, center.z() + 4), 6, 6);
        var behind = new Lot(ResourceId.parse("house"), new Position(center.x() - 19, floor, center.z() + 4), 6, 6);
        village.plan().add(house);
        village.plan().add(behind);
        java.util.function.IntBinaryOperator pathsAt = (fromX, toX) -> (int) BlockPos.betweenClosedStream(
                        new BlockPos(center.x() + fromX, floor, center.z() - 1), new BlockPos(center.x() + toX, floor, center.z() + 1))
                .filter(pos -> level.getBlockState(pos).is(Blocks.DIRT_PATH)).count();

        int alone = new LevelFootpaths(level).connect(village, behind, Optional.empty());
        int before = pathsAt.applyAsInt(com.devscafe.citymustgrow.core.planning.Avenues.HEART, 20);
        int laid = new LevelFootpaths(level, at -> east).connect(village, house, Optional.empty());
        int avenue = pathsAt.applyAsInt(com.devscafe.citymustgrow.core.planning.Avenues.HEART, 20);
        int beyond = pathsAt.applyAsInt(21, 23);
        int again = new LevelFootpaths(level, at -> east).connect(village, house, Optional.empty());

        // In the game: the avenues of the level's seed for whoever plans lots or lays ways, and none with the system switched off.
        var file = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().configFile();
        var kept = file.config();
        var ofTheSeed = com.devscafe.citymustgrow.core.planning.Avenues.of(level.getSeed(), center);
        var inTheGame = com.devscafe.citymustgrow.common.building.VillageAvenues.planner(level).avenues().apply(center);
        var theGrowths = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().runtime().orElseThrow()
                .dimension(level.dimension()).orElseThrow().growth().footpaths().avenues().apply(center);
        com.devscafe.citymustgrow.core.planning.Avenues switchedOff;
        try {
            file.use(kept.with(kept.switches().without(com.devscafe.citymustgrow.core.app.Switches.System.AVENUES)));
            switchedOff = com.devscafe.citymustgrow.common.building.VillageAvenues.planner(level).avenues().apply(center);
        } finally {
            file.use(kept);
        }

        villages(helper).remove(village.id());
        helper.assertTrue(inTheGame.equals(ofTheSeed) && !ofTheSeed.arms().isEmpty(), "the game's planner keeps off the avenues of the seed: "
                + inTheGame + ", of the seed " + ofTheSeed);
        helper.assertTrue(theGrowths.equals(ofTheSeed), "and the growth of the level's villages lays those same avenues: " + theGrowths);
        helper.assertTrue(switchedOff.arms().isEmpty(), "with the avenues system off a village has none: " + switchedOff);
        helper.assertTrue(alone > 0 && before == 0, "with no avenues a house gets its footpath and no avenue: laid " + alone
                + ", on the avenue's line " + before);
        helper.assertTrue(avenue == 27, "the avenue is laid three wide from the heart's edge (12) out to the house's end (20): 27 blocks, got "
                + avenue);
        helper.assertTrue(beyond == 0, "and no further than the house: got " + beyond + " past it");
        helper.assertTrue(laid >= avenue, "what was laid counts the avenue: " + laid + " of which the avenue " + avenue);
        helper.assertTrue(again == 0, "laid once, nothing is laid again: " + again);
        helper.succeed();
    }

    /** The barrier roof of the 48 x 48 arena. */
    private static final int ARENA_ROOF = 8;

    private static Lot lot(GameTestHelper helper, ResourceId building, BlockPos corner, int width, int depth) {
        var at = helper.absolutePos(corner);
        return new Lot(building, new Position(at.getX(), at.getY(), at.getZ()), width, depth);
    }

    private static void expect(GameTestHelper helper, ConstructionWorld.Result actual, ConstructionWorld.Result expected) {
        helper.assertTrue(actual == expected, "expected " + expected + ", got " + actual);
    }

    private static Placement air() {
        return new Placement(0, 0, 0, Placement.NO_STATE, Placement.Kind.AIR);
    }

    private static Placement fill() {
        return new Placement(0, -1, 0, Placement.NO_STATE, Placement.Kind.FILL);
    }

    private static Position position(BlockPos pos) {
        return new Position(pos.getX(), pos.getY(), pos.getZ());
    }

    private static Village foundVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                "Obras Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }
}
