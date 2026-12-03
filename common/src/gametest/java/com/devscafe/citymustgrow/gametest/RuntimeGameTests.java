package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.execute;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;

/** The mod is loaded, wired to the server lifecycle and ticking on this loader. */
final class RuntimeGameTests {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;

    private RuntimeGameTests() {
    }

    static void runtimeAnswersDebugCommand(GameTestHelper helper) {
        helper.assertTrue(execute(helper, "citymustgrow debug") == 1, "debug command should report the running runtime");
        helper.succeed();
    }

    static void foundCommandStoresVillage(GameTestHelper helper) {
        var name = "GameTest " + UUID.randomUUID();

        execute(helper, "citymustgrow debug found " + name);

        helper.assertTrue(villages(helper).all().stream().anyMatch(village -> village.name().equals(name)),
                "founded village should be in the saved data");
        helper.succeed();
    }

    static void simulationFollowsGameTime(GameTestHelper helper) {
        var level = helper.getLevel();
        long now = level.getGameTime();
        var village = Village.found(new VillageId(UUID.randomUUID()), "Behind schedule", level.getSeed(), now - 3 * DAY);
        village.growPopulation(2);
        villages(helper).save(village);

        helper.succeedWhen(() -> helper.assertTrue(village.simulatedUntil() >= now - DAY + 1,
                "scheduler should catch the village up to the game clock, but it is at day "
                        + village.simulatedUntil() / DAY));
    }
}
