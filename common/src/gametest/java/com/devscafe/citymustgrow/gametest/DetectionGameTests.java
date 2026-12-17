package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.execute;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.SettlementDetector;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Vanilla POIs (bell + beds) turn into named villages, stored per dimension.
 *
 * <p>A bell only becomes a village with no other village within 96 blocks, so the bell test runs
 * alone ({@code citymustgrow:detection_solo}): any test of the same batch that keeps a village
 * of its own alive a while would otherwise stop the detection (the old flake of this test).
 */
final class DetectionGameTests {

    private static final BlockPos BELL = new BlockPos(0, 1, 0);

    private DetectionGameTests() {
    }

    /** A bell with beds becomes a named village, which starts with its founding stock. */
    static void bellWithBedsBecomesNamedVillage(GameTestHelper helper) {
        helper.setBlock(BELL, Blocks.BELL.defaultBlockState());
        IntStream.range(0, SettlementDetector.MIN_HOMES).forEach(i ->
                helper.setBlock(new BlockPos(3, 1, i * 2), Blocks.RED_BED.defaultBlockState()
                        .setValue(BedBlock.PART, BedPart.HEAD)));
        var bell = helper.absolutePos(BELL);
        var expectedCenter = SettlementScanner.position(bell);
        // What other tests left standing on their plots (a bell here, beds there) may have been founded
        // as a village by the world's own scan meanwhile: within the spacing, it would keep this one out.
        villages(helper).all().stream()
                .filter(village -> village.site().center().horizontalDistanceSquared(expectedCenter)
                        < (long) SettlementDetector.MIN_SPACING * SettlementDetector.MIN_SPACING)
                .map(Village::id)
                .toList()
                .forEach(villages(helper)::remove);

        // POIs are registered on the next server task, so scan until they show up.
        helper.succeedWhen(() -> {
            executeAt(helper, bell, "citymustgrow debug scan");
            var matches = villages(helper).all().stream()
                    .filter(village -> village.site().center().equals(expectedCenter))
                    .toList();
            // A village another test left within the spacing keeps this one from being founded: it is named.
            helper.assertTrue(matches.size() == 1, "expected exactly one village at the bell, got " + matches.size()
                    + "; villages within " + SettlementDetector.MIN_SPACING + " blocks: " + villages(helper).all().stream()
                            .filter(village -> village.site().center().horizontalDistanceSquared(expectedCenter)
                                    < (long) SettlementDetector.MIN_SPACING * SettlementDetector.MIN_SPACING)
                            .map(village -> village.name() + " at " + village.site().center())
                            .toList());
            var village = matches.getFirst();
            helper.assertTrue(!village.name().isBlank(), "detected village should be named");
            // A village found in the world brings its founding stock, so its first day is not idle: the
            // logs pay for its warehouse chest at once (StorehouseGameTests) and the market has a treasury.
            helper.assertTrue(village.stockpile().amount(ResourceId.parse("oak_log")) > 0
                            && village.stockpile().amount(ResourceId.parse("emerald")) > 0,
                    "a found village should start with its founding stock, has " + village.stockpile().snapshot());
            villages(helper).remove(village.id()); // do not shadow tests in later batches
        });
    }

    static void villagesAreStoredPerDimension(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var name = "Nether " + UUID.randomUUID();

        execute(helper, "execute in minecraft:the_nether run citymustgrow debug found " + name);

        helper.assertTrue(hasVillage(villages(server.getLevel(Level.NETHER)), name), "village should be in the nether");
        helper.assertTrue(!hasVillage(villages(server.overworld()), name), "village must not leak into the overworld");
        helper.succeed();
    }

    private static boolean hasVillage(VillagesSavedData data, String name) {
        return data.all().stream().map(Village::name).anyMatch(name::equals);
    }
}
