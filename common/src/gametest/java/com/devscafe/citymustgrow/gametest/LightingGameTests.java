package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.defense.LevelLighting;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.VillageTier;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;

/**
 * The village lights its dark edge: the spotter marks a dark spot with a fence post on natural
 * ground (never on a path or in a lot), and the builder puts a light on it, paid from the stock:
 * a torch for a hamlet, a tall lantern post for a town with iron to spare.
 */
final class LightingGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    private static final int ROOF = 12;

    private LightingGameTests() {
    }

    static void theSpotterMarksADarkSpotAndTheBuilderLightsIt(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        // A path and a lot right where the spotter stands: the post goes beside them, not on them.
        BlockPos.betweenClosed(new BlockPos(4, 0, 4), new BlockPos(8, 0, 4))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.DIRT_PATH));
        var village = village(helper);
        var corner = helper.absolutePos(new BlockPos(4, 0, 6));
        village.plan().add(new Lot(ResourceId.parse("house"), new Position(corner.getX(), corner.getY(), corner.getZ()), 3, 3));
        var lighting = new LevelLighting(helper.getLevel());

        var post = lighting.markDarkSpot(village, helper.absolutePos(new BlockPos(6, 1, 5))).orElseThrow(
                () -> helper.assertionException(Component.literal("a dark spot should be marked")));
        helper.assertTrue(helper.getLevel().getBlockState(post).is(Blocks.OAK_FENCE), "the mark is a fence post");
        helper.assertTrue(!helper.getLevel().getBlockState(post.below()).is(Blocks.DIRT_PATH), "never on the path");
        var lot = village.plan().lots().getFirst();
        helper.assertTrue(lot.distanceSquaredTo(SettlementScanner.position(post)) > 1, "never in (or right by) a lot: " + post);
        var mark = lighting.marks(village).getFirst();

        helper.assertTrue(!lighting.light(village, mark), "with no log nor coal there is no lamp");
        village.stockpile().deposit(ResourceId.parse("oak_log"), 2);
        village.stockpile().deposit(ResourceId.parse("coal"), 1);
        helper.assertTrue(lighting.light(village, mark), "the builder lights the post");
        helper.assertTrue(helper.getLevel().getBlockState(post.above()).is(Blocks.TORCH), "a hamlet's lamp is a torch");
        helper.assertTrue(village.stockpile().amount(ResourceId.parse("coal")) == 0
                && village.stockpile().amount(ResourceId.parse("oak_log")) == 1, "the lamp is paid from the stock");
        helper.assertTrue(lighting.marks(village).isEmpty(), "a lit post is no longer marked");

        // A town with iron puts up a tall lantern post.
        var hall = helper.absolutePos(new BlockPos(16, 0, 16));
        village.plan().add(new Lot(VillageTier.TOWN_HALL, new Position(hall.getX(), hall.getY(), hall.getZ()), 3, 3));
        village.growPopulation(VillageTier.TOWN_POPULATION);
        village.stockpile().deposit(ResourceId.parse("iron_ingot"), 1);
        village.stockpile().deposit(ResourceId.parse("coal"), 1);
        var second = lighting.markDarkSpot(village, helper.absolutePos(new BlockPos(18, 1, 6))).orElseThrow(
                () -> helper.assertionException(Component.literal("a second dark spot should be marked")));
        helper.assertTrue(lighting.light(village, lighting.marks(village).getFirst()), "the town lights its post");
        helper.assertTrue(helper.getLevel().getBlockState(second.above()).is(Blocks.OAK_FENCE)
                && helper.getLevel().getBlockState(second.above(2)).is(Blocks.LANTERN), "a town's lamp is a tall lantern post");

        // A post taken away is forgotten.
        var third = lighting.markDarkSpot(village, helper.absolutePos(new BlockPos(3, 1, 20))).orElseThrow();
        helper.getLevel().removeBlock(third, false);
        helper.assertTrue(!lighting.light(village, lighting.marks(village).getFirst()) && lighting.marks(village).isEmpty(),
                "a mark whose post is gone is dropped");
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * Third playtest: a post the builder can never light kept it coming back, and the wall, which
     * comes after the lamps, was never begun. A post with something over it is forgotten.
     */
    static void aPostWithNoRoomAboveItIsForgotten(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var village = village(helper);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 2);
        village.stockpile().deposit(ResourceId.parse("coal"), 2);
        var lighting = new LevelLighting(helper.getLevel());
        var post = lighting.markDarkSpot(village, helper.absolutePos(new BlockPos(6, 1, 5)));
        if (post.isEmpty()) {
            villages(helper).remove(village.id());
            throw helper.assertionException(Component.literal("a dark spot should be marked"));
        }
        var mark = lighting.marks(village).getFirst();
        helper.getLevel().setBlockAndUpdate(post.get().above(), Blocks.OAK_PLANKS.defaultBlockState());

        boolean lit = lighting.light(village, mark);

        boolean forgotten = lighting.marks(village).isEmpty();
        long coal = village.stockpile().amount(ResourceId.parse("coal"));
        villages(helper).remove(village.id());
        helper.assertTrue(!lit, "no lamp fits under a block");
        helper.assertTrue(forgotten, "the post is forgotten, so the builder goes on to its other works");
        helper.assertTrue(coal == 2, "and nothing is paid for it, coal " + coal);
        helper.succeed();
    }

    private static Village village(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS),
                "Candeias", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        garrisoned(helper, village);
        return village;
    }
}
