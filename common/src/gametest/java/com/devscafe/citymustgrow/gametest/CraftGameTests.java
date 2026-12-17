package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.craft.LevelCrafting;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.craft.Chain;
import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** The world side of production chains (R1.33, R1.34): the craftsman's real level, and what the village keeps back. */
final class CraftGameTests {

    private static final BlockPos CENTER = new BlockPos(4, 1, 2);
    private static final ResourceId TOOLSMITH = ResourceId.parse("minecraft:toolsmith");
    private static final ResourceId WOODCUTTER = ResourceId.parse("citymustgrow:woodcutter");
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");

    private CraftGameTests() {
    }

    private static Chain chain(String name, ResourceId job) {
        return new Chain(ResourceId.parse("citymustgrow:" + name), job, 1, new TreeMap<>(Map.of(IRON, 3L)),
                new TreeMap<>(Map.of(ResourceId.parse("iron_pickaxe"), 1L)), 0, 1);
    }

    static void theCraftsmansRealLevelAndTheVillagesNeedsAreReadFromTheWorld(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes("craft-level".getBytes())),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), "Forge", 1L, 0L);
        var context = new CraftingContext();
        var crafting = new LevelCrafting(level, () -> new Crafts(List.of(chain("tools", TOOLSMITH), chain("logs", WOODCUTTER))),
                context, (v, good) -> good.equals(IRON) ? 5L : 0L);

        crafting.observe(village);
        helper.assertTrue(context.level(village.id(), TOOLSMITH) == 1, "no toolsmith yet: level 1");

        var profession = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                .getOrThrow(VillagerProfession.TOOLSMITH);
        var smith = helper.spawn(EntityType.VILLAGER, CENTER.east());
        smith.setVillagerData(smith.getVillagerData().withProfession(profession).withLevel(4));
        crafting.observe(village);

        helper.assertTrue(context.level(village.id(), TOOLSMITH) == 4, "the toolsmith's level counts: " + context.level(village.id(), TOOLSMITH));
        helper.assertTrue(context.level(village.id(), WOODCUTTER) == 1, "a mod role has no villager to look at");
        helper.assertTrue(context.reserved(village.id(), IRON) == 5, "what the next building lacks is kept back");
        smith.discard();
        helper.succeed();
    }

    /**
     * Decision oficinas-vivas §2: a villager whose job site is a workstation of the village's forge
     * is its smith; at work by it in working hours it is one of the day's craftsmen of its trade, and
     * the forge's chain makes the village's tools with it. A toolsmith whose workstation is no forge's
     * makes nothing of the forge's.
     */
    static void aForgesSmithAtWorkMakesTheVillageItsTools(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes("forge-at-work".getBytes())),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), "Bigorna", 1L, 0L);
        var recipe = com.devscafe.citymustgrow.core.structure.Structures.design(new com.devscafe.citymustgrow.core.structure.Brief(
                        "forge", 1, 1, 10, 10, 13, 13, com.devscafe.citymustgrow.core.structure.Palettes.DEFAULT, Long.MAX_VALUE, 3L))
                .orElseThrow(() -> helper.assertionException(net.minecraft.network.chat.Component.literal("no forge was designed")));
        var origin = helper.absolutePos(new BlockPos(1, 0, 1));
        var lot = new com.devscafe.citymustgrow.core.village.Lot(ResourceId.parse("citymustgrow:forge"),
                new com.devscafe.citymustgrow.core.village.Position(origin.getX(), origin.getY(), origin.getZ()),
                recipe.width(), recipe.depth());
        village.plan().add(lot);
        level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.WorksSavedData.TYPE)
                .finished(village.id(), lot, recipe.id(), 0);
        var station = com.devscafe.citymustgrow.core.app.GeneratedPlaces.of(lot, recipe.id(), 0,
                com.devscafe.citymustgrow.core.structure.Anchor.Kind.WORKSTATION).getFirst().at();
        var stationPos = new BlockPos(station.x(), station.y(), station.z());

        var forgeChain = new Chain(ResourceId.parse("citymustgrow:forge_axes"), TOOLSMITH, 1,
                new TreeMap<>(Map.of(IRON, 3L)), new TreeMap<>(Map.of(ResourceId.parse("iron_axe"), 1L)), 0, 1,
                java.util.Optional.of(ResourceId.parse("citymustgrow:forge")));
        var context = new CraftingContext();
        var crafting = new LevelCrafting(level, () -> new Crafts(List.of(forgeChain)), context, (v, good) -> 0L);
        var profession = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                .getOrThrow(VillagerProfession.TOOLSMITH);

        // A toolsmith of another workstation, standing by the forge's: no smith of the forge.
        var stranger = EntityType.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        stranger.setVillagerData(stranger.getVillagerData().withProfession(profession));
        stranger.snapTo(stationPos.getX() + 0.5, stationPos.getY(), stationPos.getZ() + 0.5);
        level.addFreshEntity(stranger);
        stranger.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE,
                net.minecraft.core.GlobalPos.of(level.dimension(), stationPos.offset(40, 0, 40)));
        crafting.observe(village);
        helper.assertTrue(context.craftsmen(village.id(), TOOLSMITH) == 0, "a toolsmith of no forge is not its smith");

        // The forge's own smith, at work by its workstation.
        var smith = EntityType.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        smith.setVillagerData(smith.getVillagerData().withProfession(profession));
        smith.snapTo(stationPos.getX() + 0.5, stationPos.getY(), stationPos.getZ() + 0.5);
        level.addFreshEntity(smith);
        smith.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE,
                net.minecraft.core.GlobalPos.of(level.dimension(), stationPos));
        crafting.observe(village);
        helper.assertTrue(context.craftsmen(village.id(), TOOLSMITH) == 1,
                "the forge's smith worked there today: " + context.craftsmen(village.id(), TOOLSMITH));

        village.stockpile().deposit(IRON, 6);
        new com.devscafe.citymustgrow.core.sim.Crafting(new Crafts(List.of(forgeChain)), context)
                .simulateDay(village, new com.devscafe.citymustgrow.core.sim.DayContext(0,
                        com.devscafe.citymustgrow.core.kernel.SimRandom.seeded(1)));
        helper.assertTrue(village.stockpile().amount(ResourceId.parse("iron_axe")) == 1,
                "one smith, one axe a day: " + village.stockpile().amount(ResourceId.parse("iron_axe")));
        helper.assertTrue(village.stockpile().amount(IRON) == 3, "three ingots spent");
        smith.discard();
        stranger.discard();
        level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.WorksSavedData.TYPE)
                .forget(village.id(), lot);
        helper.succeed();
    }
}
