package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Places blueprint blocks in a {@link ServerLevel}. Only air, plants, fluids, leaves and natural
 * ground are ever replaced: anything else in the way (a player's build, a chest, a road) is left
 * alone and the step is skipped. Blocks are set without neighbour updates, like vanilla structure
 * placement, so doors, beds and torches stay as the template has them. Respects
 * {@code mob_griefing} (the builder waits while it is off).
 */
public final class LevelConstruction implements ConstructionWorld {

    private static final List<TagKey<Block>> NATURAL = List.of(BlockTags.DIRT, BlockTags.SAND,
            BlockTags.BASE_STONE_OVERWORLD, BlockTags.LEAVES, BlockTags.SNOW, BlockTags.TERRACOTTA);

    private final ServerLevel level;
    private final TemplateBlueprints blueprints;
    private final Map<Placement.Kind, BiFunction<BlockPos, BlockState, Result>> byKind;

    public LevelConstruction(ServerLevel level, TemplateBlueprints blueprints) {
        this.level = level;
        this.blueprints = blueprints;
        this.byKind = Map.of(
                Placement.Kind.FILL, (pos, unused) -> fill(pos),
                Placement.Kind.AIR, (pos, unused) -> clear(pos),
                Placement.Kind.SOLID, this::build);
    }

    @Override
    public Result place(Position at, Blueprint blueprint, Placement placement, int rotation) {
        var pos = new BlockPos(at.x(), at.y(), at.z());
        if (!level.isLoaded(pos) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Result.UNLOADED;
        }
        var target = placement.kind() == Placement.Kind.SOLID
                ? blueprints.find(blueprint.id()).map(loaded -> loaded.palette().get(placement.state()))
                        .map(state -> turned(state, rotation))
                        .orElse(null)
                : null;
        if (placement.kind() == Placement.Kind.SOLID && target == null) {
            return Result.SKIPPED;
        }
        return byKind.get(placement.kind()).apply(pos, target);
    }

    private Result fill(BlockPos pos) {
        var current = level.getBlockState(pos);
        return current.isAir() || current.canBeReplaced() ? set(pos, Blocks.DIRT.defaultBlockState()) : Result.UNCHANGED;
    }

    private Result clear(BlockPos pos) {
        var current = level.getBlockState(pos);
        if (current.isAir()) {
            return Result.UNCHANGED;
        }
        return isClearable(current) ? set(pos, Blocks.AIR.defaultBlockState()) : Result.SKIPPED;
    }

    private Result build(BlockPos pos, BlockState target) {
        var current = level.getBlockState(pos);
        if (current.equals(target)) {
            return Result.UNCHANGED;
        }
        return current.isAir() || isClearable(current) ? set(pos, target) : Result.SKIPPED;
    }

    private Result set(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        return Result.PLACED;
    }

    /**
     * The block state turned by {@code rotation} clockwise quarter turns. NeoForge deprecates
     * {@code BlockState#rotate(Rotation)} in favour of a level-aware overload that vanilla and Fabric
     * do not have; this shared code must compile on both, so the vanilla call is kept here only.
     */
    @SuppressWarnings("deprecation")
    public static BlockState turned(BlockState state, int rotation) {
        return state.rotate(Rotation.values()[Math.floorMod(rotation, 4)]);
    }

    /** Things nobody built: plants, fluids, snow layers, leaves and natural ground. */
    private static boolean isClearable(BlockState state) {
        return state.canBeReplaced() || NATURAL.stream().anyMatch(state::is);
    }
}
