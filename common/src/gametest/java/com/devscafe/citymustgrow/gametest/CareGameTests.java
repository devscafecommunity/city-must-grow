package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.care.LevelCare;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/**
 * Villagers look after each other: in the morning the armorer mends a worn golem with an ingot of
 * the village's iron (once a day, not without iron), and the cleric heals a wounded villager.
 */
final class CareGameTests {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");

    private CareGameTests() {
    }

    static void theSmithMendsTheGolemAndTheClericHealsTheWounded(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Mezinhas", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        var smith = villager(helper, new BlockPos(4, 1, 4), VillagerProfession.ARMORER);
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(5, 1, 4));
        golem.setNoAi(true);
        golem.setHealth(golem.getMaxHealth() - 40);
        var cleric = villager(helper, new BlockPos(11, 1, 4), VillagerProfession.CLERIC);
        var wounded = villager(helper, new BlockPos(12, 1, 4), VillagerProfession.NONE);
        wounded.setHealth(8);
        var care = new LevelCare(level, villages(helper), id -> true);

        care.tend(village, true);
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth() - 40, "no iron in stock, no mending");
        helper.assertTrue(wounded.getHealth() == wounded.getMaxHealth(), "the cleric heals the wounded villager");

        village.stockpile().deposit(IRON, 2);
        care.tend(village, false);
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth() - 40, "golems are mended in the morning");
        care.tend(village, true);
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth() - 15, "the smith mends 25 with an ingot, got "
                + golem.getHealth());
        helper.assertTrue(village.stockpile().amount(IRON) == 1, "the ingot comes from the stock");
        care.tend(village, true);
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth() - 15 && village.stockpile().amount(IRON) == 1,
                "once a day");

        smith.discard();
        golem.discard();
        cleric.discard();
        wounded.discard();
        villages(helper).remove(village.id());
        helper.succeed();
    }

    private static Villager villager(GameTestHelper helper, BlockPos at, ResourceKey<VillagerProfession> profession) {
        var villager = helper.spawn(EntityType.VILLAGER, at);
        villager.setNoAi(true);
        var holder = helper.getLevel().registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).getOrThrow(profession);
        villager.setVillagerData(villager.getVillagerData().withProfession(holder));
        return villager;
    }
}
