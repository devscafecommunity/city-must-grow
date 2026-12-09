package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.execute;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;

import com.devscafe.citymustgrow.common.edit.EditWand;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * The mod's world editor, through its commands. One test for all of it: the console has one
 * editing session, and tests run side by side.
 */
public final class EditorGameTests {

    private static final String EDIT = "citymustgrow edit ";

    private EditorGameTests() {
    }

    public static void theEditorSetsCopiesPastesAndUndoes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Everything is counted from the middle of the plot in the world's own axes: plots are turned.
        var o = helper.absolutePos(new BlockPos(12, 1, 12));
        var wrong = new ArrayList<String>();
        try {
            run(helper, level, o, wrong);
        } finally {
            for (var pos : BlockPos.betweenClosed(o.offset(-9, 0, -9), o.offset(9, 8, 9))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 816);
            }
            execute(helper, EDIT + "desel");
        }
        helper.assertTrue(wrong.isEmpty(), "the editor does what it is told: " + wrong);
        helper.succeed();
    }

    private static void run(GameTestHelper helper, ServerLevel level, BlockPos o, ArrayList<String> wrong) {
        var far = o.offset(2, 1, 2);
        check(wrong, "set before selecting is refused", execute(helper, EDIT + "set minecraft:stone") == 0);
        check(wrong, "pos1", execute(helper, EDIT + "pos1 " + at(o)) == 1);
        check(wrong, "pos2", execute(helper, EDIT + "pos2 " + at(far)) == 1);

        // Set, replace, count, undo and redo.
        check(wrong, "set", execute(helper, EDIT + "set minecraft:stone") == 1);
        check(wrong, "the box is stone", all(level, o, far, Blocks.STONE) && level.getBlockState(o.offset(3, 0, 0)).isAir());
        check(wrong, "replace", execute(helper, EDIT + "replace minecraft:stone minecraft:oak_planks") == 1);
        check(wrong, "the box is planks", all(level, o, far, Blocks.OAK_PLANKS));
        check(wrong, "count", execute(helper, EDIT + "count minecraft:oak_planks") == 18);
        check(wrong, "undo the replace", execute(helper, EDIT + "undo") == 1 && all(level, o, far, Blocks.STONE));
        check(wrong, "undo the set", execute(helper, "cmg edit undo") == 1 && all(level, o, far, Blocks.AIR));
        check(wrong, "nothing more to undo", execute(helper, EDIT + "undo") == 0);
        check(wrong, "redo twice", execute(helper, EDIT + "redo 2") == 1 && all(level, o, far, Blocks.OAK_PLANKS));
        check(wrong, "undo once more", execute(helper, EDIT + "undo") == 1 && all(level, o, far, Blocks.STONE));

        // Walls of fence join each other; the middle column keeps its stone.
        check(wrong, "walls", execute(helper, EDIT + "walls minecraft:oak_fence") == 1);
        var side = level.getBlockState(o.offset(1, 0, 0));
        check(wrong, "a fence in a wall is joined east and west: " + side, side.is(Blocks.OAK_FENCE)
                && side.getValue(FenceBlock.EAST) && side.getValue(FenceBlock.WEST));
        check(wrong, "the middle is still stone", level.getBlockState(o.offset(1, 0, 1)).is(Blocks.STONE));
        check(wrong, "undo the walls", execute(helper, EDIT + "undo") == 1 && all(level, o, far, Blocks.STONE));

        // Something to tell one corner from another, and something that holds goods.
        level.setBlock(o.offset(2, 0, 0), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        var chest = o.offset(1, 1, 1);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 3));

        // Copy, turn a quarter and paste: (x, z) goes to (-z, x) about whoever copied.
        var p = o.offset(-4, 0, -4);
        check(wrong, "copy", executeAt(helper, o, EDIT + "copy") == 1);
        check(wrong, "rotate", execute(helper, EDIT + "rotate 90") == 1);
        check(wrong, "rotate by a slant is refused", execute(helper, EDIT + "rotate 45") == 0);
        check(wrong, "paste", executeAt(helper, p, EDIT + "paste") == 1);
        check(wrong, "the gold turned with the box", level.getBlockState(p.offset(0, 0, 2)).is(Blocks.GOLD_BLOCK));
        check(wrong, "the chest kept its goods", holdsDiamonds(level, p.offset(-1, 1, 1)));
        check(wrong, "the copied box is as it was", level.getBlockState(o.offset(2, 0, 0)).is(Blocks.GOLD_BLOCK)
                && holdsDiamonds(level, chest));
        check(wrong, "undo the paste", execute(helper, EDIT + "undo") == 1
                && all(level, p.offset(-2, 0, 0), p.offset(0, 1, 2), Blocks.AIR));

        // Move and stack.
        check(wrong, "move", execute(helper, EDIT + "move 3 up") == 1);
        check(wrong, "the box moved up", level.getBlockState(o.offset(2, 3, 0)).is(Blocks.GOLD_BLOCK)
                && holdsDiamonds(level, chest.above(3)) && all(level, o, far, Blocks.AIR));
        check(wrong, "the selection went with it", execute(helper, EDIT + "count minecraft:gold_block") == 1);
        check(wrong, "undo the move", execute(helper, EDIT + "undo") == 1 && holdsDiamonds(level, chest)
                && all(level, o.above(3), far.above(3), Blocks.AIR));
        check(wrong, "select again", execute(helper, EDIT + "pos1 " + at(o)) == 1 && execute(helper, EDIT + "pos2 " + at(far)) == 1);
        check(wrong, "stack", execute(helper, EDIT + "stack 2 up") == 1);
        check(wrong, "two more boxes on top", level.getBlockState(o.offset(2, 2, 0)).is(Blocks.GOLD_BLOCK)
                && level.getBlockState(o.offset(2, 4, 0)).is(Blocks.GOLD_BLOCK) && holdsDiamonds(level, chest.above(4))
                && level.getBlockState(o.offset(2, 6, 0)).isAir());
        check(wrong, "undo the stack", execute(helper, EDIT + "undo") == 1 && all(level, o.above(2), far.above(4), Blocks.AIR));

        // Growing the selection.
        check(wrong, "expand", execute(helper, EDIT + "expand 2 up") == 1);
        check(wrong, "set the taller box", execute(helper, EDIT + "set minecraft:glass") == 1
                && all(level, o, far.above(2), Blocks.GLASS) && level.getBlockState(o.above(4)).isAir());
        check(wrong, "undo brings the chest back with its goods", execute(helper, EDIT + "undo") == 1 && holdsDiamonds(level, chest));
        check(wrong, "contract", execute(helper, EDIT + "contract 2 down") == 1
                && execute(helper, EDIT + "count minecraft:gold_block") == 1 && execute(helper, EDIT + "count minecraft:air") == 0);

        // Saved as a structure template, and read back; the game's own templates are read too.
        check(wrong, "save", execute(helper, EDIT + "save citymustgrow:test/editor_box") == 1);
        check(wrong, "cut", executeAt(helper, o, EDIT + "cut") == 1 && all(level, o, far, Blocks.AIR));
        check(wrong, "load", execute(helper, EDIT + "load citymustgrow:test/editor_box") == 1);
        check(wrong, "paste the saved box", executeAt(helper, p, EDIT + "paste") == 1
                && level.getBlockState(p.offset(2, 0, 0)).is(Blocks.GOLD_BLOCK) && holdsDiamonds(level, p.offset(1, 1, 1)));
        check(wrong, "flip", execute(helper, EDIT + "flip east") == 1);
        check(wrong, "paste it flipped", executeAt(helper, o, EDIT + "paste noair") == 1
                && level.getBlockState(o.offset(-2, 0, 0)).is(Blocks.GOLD_BLOCK));
        check(wrong, "a village house loads", execute(helper, EDIT + "load minecraft:village/plains/houses/plains_small_house_1") == 1);
        check(wrong, "no such template", execute(helper, EDIT + "load citymustgrow:test/nothing_here") == 0);

        // Too much at once is refused, and nothing an edit removed lies on the ground.
        check(wrong, "a huge selection", execute(helper, EDIT + "pos2 " + at(o.offset(120, 60, 120))) == 1
                && execute(helper, EDIT + "set minecraft:stone") == 0);
        var dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(12));
        check(wrong, "nothing dropped: " + dropped, dropped.isEmpty());

        check(wrong, "the wand is a marked axe, and a plain axe is not", EditWand.isWand(EditWand.stack())
                && !EditWand.isWand(new ItemStack(Items.WOODEN_AXE)));
    }

    private static void check(ArrayList<String> wrong, String what, boolean right) {
        if (!right) {
            wrong.add(what);
        }
    }

    private static String at(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static boolean all(ServerLevel level, BlockPos from, BlockPos to, net.minecraft.world.level.block.Block block) {
        for (var pos : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(pos).is(block)) {
                return false;
            }
        }
        return true;
    }

    private static boolean holdsDiamonds(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ChestBlockEntity chest && chest.getItem(0).is(Items.DIAMOND)
                && chest.getItem(0).getCount() == 3;
    }
}
