package com.devscafe.citymustgrow.common.edit;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * The editor's wand: a wooden axe marked as one (any other axe is an axe). In an operator's main
 * hand, a left click on a block picks the first corner and a right click the second.
 */
public final class EditWand {

    private static final String MARK = "citymustgrow_wand";

    private final EditSessions sessions;

    public EditWand(EditSessions sessions) {
        this.sessions = sessions;
    }

    public static ItemStack stack() {
        var wand = new ItemStack(Items.WOODEN_AXE);
        var tag = new CompoundTag();
        tag.putBoolean(MARK, true);
        wand.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        wand.set(DataComponents.CUSTOM_NAME, Component.literal("City Must Grow wand").withStyle(ChatFormatting.AQUA));
        return wand;
    }

    public static boolean isWand(ItemStack stack) {
        var custom = stack.get(DataComponents.CUSTOM_DATA);
        return stack.is(Items.WOODEN_AXE) && custom != null && custom.copyTag().getBooleanOr(MARK, false);
    }

    /** Loader hook: a block was left-clicked. Anything but {@code PASS} stops the click there. */
    public InteractionResult onAttack(Player player, InteractionHand hand, BlockPos pos) {
        return pick(player, hand, pos, true);
    }

    /** Loader hook: a block was right-clicked. */
    public InteractionResult onUse(Player player, InteractionHand hand, BlockPos pos) {
        return pick(player, hand, pos, false);
    }

    private InteractionResult pick(Player player, InteractionHand hand, BlockPos pos, boolean first) {
        if (hand != InteractionHand.MAIN_HAND || !isWand(player.getMainHandItem())) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer builder)) {
            // The client's side of the click: nothing is broken or used while the server decides.
            return InteractionResult.SUCCESS;
        }
        if (!Commands.LEVEL_GAMEMASTERS.check(builder.permissions())) {
            return InteractionResult.PASS;
        }
        var session = sessions.of(builder.getUUID());
        var in = builder.level().dimension();
        session.pick(first, in, pos);
        var selected = session.selection(in);
        var size = selected.map(box -> " (%dx%dx%d, %d blocks)".formatted(box.width(), box.height(), box.depth(), box.volume()))
                .orElse("");
        builder.displayClientMessage(Component.literal("%s corner: %d %d %d%s".formatted(first ? "first" : "second",
                pos.getX(), pos.getY(), pos.getZ(), size)), true);
        return InteractionResult.SUCCESS;
    }
}
