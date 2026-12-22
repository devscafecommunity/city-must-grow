package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.defense.VillageOutline;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A test alone in its batch starts on clear ground, as if no test had run before it.
 *
 * <p>All the tests share one world. The batches run one after another in an order that differs on
 * every run, each box some blocks from the last, and what a test built stays where it stood. A
 * village takes every bed, bell and workplace within {@link VillageOutline#RADIUS} of its center
 * for its own (its outline, and so its rounds and its wall, go out to them), its guards whose
 * village is gone are taken in by the next, and every scheduler job walks every village in the
 * book. So a test whose result hangs on any of that passed or failed by what the batches before it
 * happened to leave beside it: the same code, a different test failing on each run.
 *
 * <p>A test is given a batch of its own by an environment no other test names
 * ({@code data/citymustgrow/test_environment/*_solo.json}). Nothing else runs then, so all that is
 * round its box is left over, and is cleared before it starts. A test that shares its batch is
 * left as it is: what is round it is its neighbours' and in use.
 */
final class Alone {

    private Alone() {
    }

    /**
     * Runs {@code test}; if it is the only test of its batch, on cleared ground. The test starts in
     * the same tick, from here: a test started from inside {@code runAfterDelay} that then asks for
     * a delay of its own changes the table of delays while the game walks it, and stops the server.
     */
    static void start(GameTestHelper helper, String name, Consumer<GameTestHelper> test) {
        if (inItsBatch(helper, name)) {
            clear(helper);
        }
        test.accept(helper);
    }

    /** Whether the test of this name is the only one of its environment, and so of its batch. */
    static boolean inItsBatch(GameTestHelper helper, String name) {
        var instances = helper.getLevel().registryAccess().lookupOrThrow(Registries.TEST_INSTANCE);
        var key = ResourceKey.create(Registries.TEST_INSTANCE, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, name));
        return instances.get(key)
                .filter(own -> instances.listElements().filter(other -> other.value().batch().equals(own.value().batch())).count() == 1)
                .isPresent();
    }

    /**
     * Clears what earlier tests left: every village in the book, and round this test's box, as far
     * as a village in it reaches, the points of interest and whoever stands there. What is inside
     * the box is the test's own and stays.
     */
    static void clear(GameTestHelper helper) {
        var level = helper.getLevel();
        var villages = GameTestSupport.villages(helper);
        List.copyOf(villages.all()).forEach(village -> villages.remove(village.id()));
        var own = helper.getBounds();
        int reach = (int) Math.ceil(Math.max(own.getXsize(), own.getZsize()) / 2) + VillageOutline.RADIUS;
        level.getPoiManager().getInSquare(type -> true, BlockPos.containing(own.getCenter()), reach, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .filter(pos -> !own.contains(Vec3.atCenterOf(pos)))
                .toList()
                .forEach(pos -> forget(helper, pos));
        level.getEntities((Entity) null, own.inflate(reach, level.getHeight(), reach),
                        entity -> !(entity instanceof Player) && !own.contains(entity.position()))
                .forEach(Entity::discard);
    }

    /**
     * Takes a point of interest's block away, and the point with it at once: the game forgets it
     * when the block goes, but only once the server next runs its tasks if it is in the middle of one.
     */
    private static void forget(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (level.getPoiManager().getType(pos).isPresent()) {
            level.getPoiManager().remove(pos);
        }
    }
}
