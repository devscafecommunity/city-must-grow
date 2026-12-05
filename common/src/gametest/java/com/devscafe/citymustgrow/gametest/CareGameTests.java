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
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth(), "the smith mends the golem whole, got "
                + golem.getHealth());
        helper.assertTrue(village.stockpile().amount(IRON) == 0, "two ingots (25 each) from the stock");
        golem.setHealth(golem.getMaxHealth() - 40);
        village.stockpile().deposit(IRON, 2);
        care.tend(village, true);
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth() - 40 && village.stockpile().amount(IRON) == 2,
                "once a day");

        // Short of iron, another golem is mended as far as the iron goes.
        golem.discard();
        village.stockpile().withdrawUpTo(IRON, 1);
        golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(5, 1, 4));
        golem.setNoAi(true);
        golem.setHealth(golem.getMaxHealth() - 40);
        care.tend(village, true);
        helper.assertTrue(golem.getHealth() == golem.getMaxHealth() - 15 && village.stockpile().amount(IRON) == 0,
                "one ingot mends 25, got " + golem.getHealth());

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
