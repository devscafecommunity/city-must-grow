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
}
