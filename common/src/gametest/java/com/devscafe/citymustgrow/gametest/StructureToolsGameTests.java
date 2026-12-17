package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.execute;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** The tools the structure generator is refined with, through their commands. */
public final class StructureToolsGameTests {

    private static final String STRUCTURE = "citymustgrow debug structure ";
    private static final String HOUSE = "citymustgrow:generated/house/v" + HouseGenerator.VERSION
            + "/7x7/1f1b/oak/0000000000000000";

    private StructureToolsGameTests() {
    }

    /**
     * A gallery raises one house per seed with a sign by each, the nearest is inspected by walking
     * up to it, a recipe is inspected and raised by its id, and a survey draws what it is asked to.
     */
    public static void aGalleryASurveyAndAnInspectionOfGeneratedHouses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Counted from the middle of the plot in the world's own axes: plots are turned, the command is not.
        var middle = helper.absolutePos(new BlockPos(12, 1, 12));
        var from = middle.offset(-9, 0, -4);
        var wrong = new ArrayList<String>();
        try {
            check(wrong, "inspect before any gallery", executeAt(helper, from, STRUCTURE + "inspect") == 0);
            check(wrong, "gallery", executeAt(helper, from, STRUCTURE + "gallery 2 7 7 1 1 oak") == 1);
            // Houses of 7 a side, 3 apart, the first 2 aside of whoever asked; a sign at each one's corner.
            var first = from.offset(2, 0, 2);
            var second = from.offset(12, 0, 2);
            check(wrong, "a sign by each house", level.getBlockEntity(first.offset(-1, 0, -1)) instanceof SignBlockEntity
                    && level.getBlockEntity(second.offset(-1, 0, -1)) instanceof SignBlockEntity);
            check(wrong, "two houses stand", doors(level, first, 7) == 2 && doors(level, second, 7) == 2);
            check(wrong, "the seeds differ on the signs", !text(level, first.offset(-1, 0, -1)).equals(text(level, second.offset(-1, 0, -1)))
                    && text(level, first.offset(-1, 0, -1)).startsWith("7x7 1f1b|oak|"));
            check(wrong, "inspect the nearest", executeAt(helper, second, STRUCTURE + "inspect") == 1);
            check(wrong, "inspect by id", execute(helper, STRUCTURE + "inspect " + HOUSE) == 1);
            check(wrong, "what is no recipe", execute(helper, STRUCTURE + "inspect minecraft:stone") == 0);
            check(wrong, "a recipe that gives nothing", execute(helper,
                    STRUCTURE + "inspect citymustgrow:generated/house/v" + HouseGenerator.VERSION + "/5x5/1f6b/oak/0000000000000000") == 0);
            check(wrong, "survey one size", execute(helper, STRUCTURE + "survey 3 7 7") == 3);
            // Every size the plot's palette allows: 7 to 15 a side under a sloped roof, 5 to 15 where it builds flat.
            int surveyed = execute(helper, STRUCTURE + "survey 1");
            check(wrong, "survey every size", surveyed == 81 || surveyed == 121);
            check(wrong, "a survey too large", execute(helper, STRUCTURE + "survey 6000") == 0);

            clear(level, middle);
            check(wrong, "raise by id", executeAt(helper, from, STRUCTURE + "raise " + HOUSE) == 1 && doors(level, first, 7) == 2);
            check(wrong, "raise what is nothing", executeAt(helper, from, STRUCTURE + "raise citymustgrow:test/nothing_here") == 0);
        } finally {
            clear(level, middle);
        }
        helper.assertTrue(wrong.isEmpty(), "the structure tools do what they are told: " + wrong);
        helper.succeed();
    }

    private static void check(ArrayList<String> wrong, String what, boolean right) {
        if (!right) {
            wrong.add(what);
        }
    }

    /** The door blocks (two halves) of a house whose ground-floor corner is at {@code corner}. */
    private static int doors(ServerLevel level, BlockPos corner, int side) {
        int found = 0;
        for (var pos : BlockPos.betweenClosed(corner, corner.offset(side - 1, 2, side - 1))) {
            if (level.getBlockState(pos).is(BlockTags.DOORS)) {
                found++;
            }
        }
        return found;
    }

    private static String text(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) {
            return "";
        }
        var front = sign.getFrontText();
        return front.getMessage(0, false).getString() + "|" + front.getMessage(1, false).getString() + "|"
                + front.getMessage(2, false).getString() + front.getMessage(3, false).getString();
    }

    /** Grass at the plot's floor and nothing above it. */
    private static void clear(ServerLevel level, BlockPos middle) {
        for (var pos : BlockPos.betweenClosed(middle.offset(-11, 0, -11), middle.offset(11, 12, 11))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 816);
        }
        for (var pos : BlockPos.betweenClosed(middle.offset(-11, -1, -11), middle.offset(11, -1, 11))) {
            level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), 2 | 816);
        }
    }
}
