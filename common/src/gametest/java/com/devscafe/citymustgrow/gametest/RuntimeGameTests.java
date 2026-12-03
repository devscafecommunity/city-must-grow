package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.execute;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** The mod is loaded, wired to the server lifecycle and ticking on this loader. */
final class RuntimeGameTests {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;
    private static final int FAR_AWAY = 100_000;
    private static final int SHIPPED_RULES = 4;

    private RuntimeGameTests() {
    }

    static void runtimeAnswersDebugCommand(GameTestHelper helper) {
        helper.assertTrue(execute(helper, "citymustgrow debug") == 1, "debug command should report the running runtime");
        helper.succeed();
    }

    /** The mod's own data pack content (jobs, foods, rules) reached the running simulation. */
    static void shippedContentIsLoaded(GameTestHelper helper) {
        int rules = execute(helper, "citymustgrow debug content");
        helper.assertTrue(rules == SHIPPED_RULES, "expected " + SHIPPED_RULES + " rules from data packs, got " + rules);
        helper.succeed();
    }

    static void foundCommandStoresVillage(GameTestHelper helper) {
        var name = "GameTest " + UUID.randomUUID();

        // Far from the test grid, so this village can never shadow detection in other tests.
        executeAt(helper, helper.absolutePos(BlockPos.ZERO).offset(FAR_AWAY, 0, 0), "citymustgrow debug found " + name);

        helper.assertTrue(villages(helper).all().stream().anyMatch(village -> village.name().equals(name)),
                "founded village should be in the saved data");
        helper.succeed();
    }

    static void simulationFollowsGameTime(GameTestHelper helper) {
        var level = helper.getLevel();
        long now = level.getGameTime();
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Behind schedule", level.getSeed(), now - 3 * DAY);
        village.growPopulation(2);
        villages(helper).save(village);

        helper.succeedWhen(() -> {
            helper.assertTrue(village.simulatedUntil() >= now - DAY + 1,
                    "scheduler should catch the village up to the game clock, but it is at day "
                            + village.simulatedUntil() / DAY);
            helper.assertTrue(village.workforce().total() == village.population(),
                    "every villager should have a job after a simulated day");
            helper.assertTrue(village.policies().lastFired().containsKey(ResourceId.parse("citymustgrow:famine")),
                    "a village with no food should have triggered the famine rule");
        });
    }
}
