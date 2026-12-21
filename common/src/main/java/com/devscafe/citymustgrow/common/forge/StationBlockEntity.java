package com.devscafe.citymustgrow.common.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What a bloomery, a forge and a smith's anvil keep between uses: the piece on it, fuel, and the
 * bloomery's charge and work. Plain state; {@link Stations} holds the rules.
 */
public final class StationBlockEntity extends BlockEntity {

    ItemStack held = ItemStack.EMPTY;
    /** Forge: ticks of burning left. Bloomery: pieces of charcoal loaded. */
    int fuel;
    /** Bloomery: pieces of ore loaded. */
    int charge;
    /** Bloomery: work done on the charge. */
    int progress;
    /** Bloomery: ticks the bellows' draught still lasts. */
    int draft;
    /** Bloomery: ticks burnt, and how many of them under the bellows. */
    int burnt;
    int blast;
    /** Bloomery: blooms waiting to be taken, and what they are of. */
    int output;
    String outputMaterial = "";

    public StationBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeContent.entityType(), pos, state);
    }

    /** The piece on the station (a copy: change it through {@link Stations}). */
    public ItemStack held() {
        return held.copy();
    }

    public int fuel() {
        return fuel;
    }

    public int charge() {
        return charge;
    }

    public int output() {
        return output;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!held.isEmpty()) {
            output.store("held", ItemStack.CODEC, held);
        }
        output.putInt("fuel", fuel);
        output.putInt("charge", charge);
        output.putInt("progress", progress);
        output.putInt("draft", draft);
        output.putInt("burnt", burnt);
        output.putInt("blast", blast);
        output.putInt("output", this.output);
        output.putString("output_material", outputMaterial);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        held = input.read("held", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        fuel = input.getIntOr("fuel", 0);
        charge = input.getIntOr("charge", 0);
        progress = input.getIntOr("progress", 0);
        draft = input.getIntOr("draft", 0);
        burnt = input.getIntOr("burnt", 0);
        blast = input.getIntOr("blast", 0);
        output = input.getIntOr("output", 0);
        outputMaterial = input.getStringOr("output_material", "");
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level != null && !held.isEmpty()) {
            Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), held);
            held = ItemStack.EMPTY;
        }
    }
}
