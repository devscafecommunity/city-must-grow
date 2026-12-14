package com.devscafe.citymustgrow.common.network;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.app.RoadDressings;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.Role;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Lays the works of a dressed road ({@link RoadDressings.Work}) in a {@link ServerLevel}, one block
 * at a time, with the rules the builder of houses keeps: only what nobody built gives way (air,
 * plants, leaves, natural ground, the trunk of a wild tree, the beaten path), and anything else in
 * the way (a player's build, a fence, a field) is left as it is and the road has a gap there. A
 * block the road owns already ({@code own}: a village's own street) may give way to a better one.
 * Air is cleared only of what nobody built; soil is made up only where there is air, water or a
 * plant.
 */
public final class LevelRoadWorks {

    private static final List<TagKey<Block>> NATURAL = List.of(BlockTags.DIRT, BlockTags.SAND,
            BlockTags.BASE_STONE_OVERWORLD, BlockTags.LEAVES, BlockTags.SNOW, BlockTags.TERRACOTTA);
    /** A trunk is followed up this many blocks looking for its leaves. */
    private static final int MAX_TRUNK = 32;
    /** The roles whose blocks make a way or its edge, in any palette. */
    private static final List<Role> WAY = List.of(Role.PAVING, Role.TRACK, Role.MASONRY, Role.MASONRY_SLAB, Role.DRESSED);
    private static Set<Block> materials;

    private final ServerLevel level;
    private final Map<String, Optional<BlockState>> states = new HashMap<>();

    public LevelRoadWorks(ServerLevel level) {
        this.level = level;
    }

    /**
     * What roads and streets are paved with: the blocks of the way and its edges in every palette,
     * and the gravel and cobbles streets were paved with before they were dressed.
     */
    public static synchronized Set<Block> materials() {
        if (materials == null) {
            var found = new HashSet<Block>(List.of(Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.ANDESITE, Blocks.DIRT_PATH));
            for (var base : java.util.stream.Stream.concat(Palettes.WOODS.stream(), java.util.stream.Stream.of(Palettes.SANDSTONE)).toList()) {
                for (var tier : Palettes.Tier.values()) {
                    Palettes.find(Palettes.key(base, tier)).ifPresent(palette -> WAY.forEach(role -> BuiltInRegistries.BLOCK
                            .getOptional(Identifier.fromNamespaceAndPath(palette.block(role).namespace(), palette.block(role).path()))
                            .ifPresent(found::add)));
                }
            }
            materials = Set.copyOf(found);
        }
        return materials;
    }

    /** Whether a block is one roads are paved with ({@link #materials}). */
    public static boolean isRoadBlock(BlockState state) {
        return materials().contains(state.getBlock());
    }

    /** A slab lying in the bottom half of its block: a road's half step. */
    public static boolean isHalfStep(BlockState state) {
        return state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
    }

    /** The block a work lays, as the game reads it; empty for a state that is no block here. */
    public Optional<BlockState> state(RoadDressings.Work work) {
        return states.computeIfAbsent(work.state(), written -> {
            try {
                return Optional.of(BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(Registries.BLOCK), written, false)
                        .blockState());
            } catch (CommandSyntaxException e) {
                CityMustGrow.LOG.warn("a road asks for {}, which is no block state here; it is left out", written);
                return Optional.empty();
            }
        });
    }

    /** Whether the work's block is in a loaded chunk. */
    public boolean isLoaded(RoadDressings.Work work) {
        return level.isLoaded(pos(work));
    }

    /**
     * Whether the work has something left to do that may be done: its block is not there yet and
     * what is there may give way, the air has something nobody built in it, or the soil is missing.
     */
    public boolean isToDo(RoadDressings.Work work, Predicate<BlockPos> own) {
        var pos = pos(work);
        if (!level.isLoaded(pos)) {
            return false;
        }
        var current = level.getBlockState(pos);
        return switch (work.kind()) {
            case SOLID, DETAIL -> state(work).filter(wanted -> !current.equals(wanted)
                    && (current.isAir() || isClearable(pos, current) || own.test(pos))).isPresent();
            // Snow falls again and water flows back: clearing them would be work with no end.
            case AIR -> !current.isAir() && !current.is(Blocks.SNOW) && current.getFluidState().isEmpty()
                    && (isClearable(pos, current) || own.test(pos));
            case FILL, FOUNDATION -> current.isAir() || current.canBeReplaced();
        };
    }

    /** Whether the work's block is there as the road wants it (a block laid, the air clear, the soil made up). */
    public boolean isDone(RoadDressings.Work work) {
        var current = level.getBlockState(pos(work));
        return switch (work.kind()) {
            case SOLID, DETAIL -> state(work).filter(current::equals).isPresent();
            case AIR -> current.isAir();
            case FILL, FOUNDATION -> !current.isAir() && !current.canBeReplaced();
        };
    }

    /** Does the work if it is {@link #isToDo}; true if a block changed. Paying for it is the caller's. */
    public boolean apply(RoadDressings.Work work, Predicate<BlockPos> own) {
        if (!isToDo(work, own)) {
            return false;
        }
        var pos = pos(work);
        var current = level.getBlockState(pos);
        var with = switch (work.kind()) {
            case SOLID, DETAIL -> state(work).orElseThrow();
            case AIR -> Blocks.AIR.defaultBlockState();
            case FILL -> Blocks.DIRT.defaultBlockState();
            case FOUNDATION -> Blocks.COBBLESTONE.defaultBlockState();
        };
        if (isWildLog(pos, current)) {
            var wood = current.getBlock();
            for (var log = pos.above(); level.getBlockState(log).is(wood) && log.getY() - pos.getY() <= MAX_TRUNK; log = log.above()) {
                level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        // A rail or a parapet joins what stands beside it (the game only tells the neighbours of the block laid).
        boolean joins = with.getBlock() instanceof net.minecraft.world.level.block.CrossCollisionBlock
                || with.getBlock() instanceof net.minecraft.world.level.block.WallBlock;
        return level.setBlockAndUpdate(pos, joins ? Block.updateFromNeighbourShapes(with, level, pos) : with);
    }

    /** Whether the work's kind takes nothing from a stock: it is not a block laid, or it is one that costs nothing. */
    public static boolean isFree(RoadDressings.Work work) {
        return !work.kind().builds() || work.item().isEmpty();
    }

    /** What nobody built: plants, snow, leaves, natural ground, gravel and clay, the beaten path, a wild tree's trunk. */
    public boolean isClearable(BlockPos pos, BlockState state) {
        return state.canBeReplaced() || NATURAL.stream().anyMatch(state::is) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY)
                || state.is(Blocks.DIRT_PATH) || isWildLog(pos, state);
    }

    /** A log of a tree that grew here: up its column of the same wood, some log touches leaves no player placed. */
    private boolean isWildLog(BlockPos pos, BlockState state) {
        if (!state.is(BlockTags.LOGS)) {
            return false;
        }
        var wood = state.getBlock();
        for (var log = pos; level.getBlockState(log).is(wood) && log.getY() - pos.getY() <= MAX_TRUNK; log = log.above()) {
            for (var direction : Direction.values()) {
                var near = level.getBlockState(log.relative(direction));
                if (near.is(BlockTags.LEAVES) && near.hasProperty(LeavesBlock.PERSISTENT) && !near.getValue(LeavesBlock.PERSISTENT)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static BlockPos pos(RoadDressings.Work work) {
        return new BlockPos(work.x(), work.y(), work.z());
    }
}
