package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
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

    /** A trunk is followed up this many blocks looking for its leaves. */
    private static final int MAX_TRUNK = 32;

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
        return isClearable(pos, current) ? replace(pos, current, Blocks.AIR.defaultBlockState()) : Result.SKIPPED;
    }

    private Result build(BlockPos pos, BlockState target) {
        var current = level.getBlockState(pos);
        if (current.equals(target)) {
            return Result.UNCHANGED;
        }
        return current.isAir() || isClearable(pos, current) ? replace(pos, current, target) : Result.SKIPPED;
    }

    /** A wild trunk goes whole, so none of it is left hanging over the building; its leaves decay. */
    private Result replace(BlockPos pos, BlockState current, BlockState with) {
        if (isWildLog(pos, current)) {
            var wood = current.getBlock();
            for (var log = pos.above(); level.getBlockState(log).is(wood) && log.getY() - pos.getY() <= MAX_TRUNK; log = log.above()) {
                level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        return set(pos, with);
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

    /**
     * Things nobody built: plants, fluids, snow layers, leaves, natural ground and the trunk of a
     * wild tree standing on the lot (R1.9: the builder used to leave it going through the house).
     */
    private boolean isClearable(BlockPos pos, BlockState state) {
        return state.canBeReplaced() || NATURAL.stream().anyMatch(state::is) || isWildLog(pos, state);
    }

    /**
     * A log of a tree that grew here: up its column of the same wood, some log touches leaves no
     * player placed. A beam in a build (no leaves, or leaves a player set) is not one.
     */
    private boolean isWildLog(BlockPos pos, BlockState state) {
        if (!state.is(BlockTags.LOGS)) {
            return false;
        }
        var wood = state.getBlock();
        for (var log = pos; level.getBlockState(log).is(wood) && log.getY() - pos.getY() <= MAX_TRUNK; log = log.above()) {
            for (var direction : Direction.values()) {
                var near = level.getBlockState(log.relative(direction));
                if (near.is(BlockTags.LEAVES) && near.hasProperty(LeavesBlock.PERSISTENT)
                        && !near.getValue(LeavesBlock.PERSISTENT)) {
                    return true;
                }
            }
        }
        return false;
    }
}
