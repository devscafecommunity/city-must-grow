package com.devscafe.citymustgrow.common.profession;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The workstation of one of the mod's own trades ({@link OwnProfession}): a plain block, the job
 * site of its trade's point of interest. What it looks like is its model's; it does nothing when
 * used, as a vanilla job site with no screen of its own.
 */
public final class WorkstationBlock extends Block {

    public static final MapCodec<WorkstationBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            OwnProfession.CODEC.fieldOf("profession").forGetter(WorkstationBlock::profession),
            propertiesCodec()).apply(instance, (profession, properties) -> new WorkstationBlock(properties, profession)));

    private final OwnProfession profession;

    public WorkstationBlock(Properties properties, OwnProfession profession) {
        super(properties);
        this.profession = profession;
    }

    /** The trade it is the workstation of. */
    public OwnProfession profession() {
        return profession;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return profession.shape();
    }
}
