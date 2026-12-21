package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.ConstructionWorld;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Places blueprint blocks in a {@link ServerLevel}. Only air, plants, fluids, leaves and natural
 * ground are ever replaced: anything else in the way (a player's build, a chest, a road) is left
 * alone and the step is skipped. Blocks are set without neighbour updates, like vanilla structure
 * placement, so doors, beds and torches stay as the template has them (both halves of a door or a
 * bed are placements of their own, turned with the building). Respects {@code mob_griefing} (the
 * builder waits while it is off).
 *
 * <p>R2.3: hollows under the lot are filled with dirt, and under its edge with cobblestone (the
 * foundation, which also holds neighbouring water back). R2.7: every block placed or cleared is
 * heard and seen (its sound, its particles), and a hard block takes the builder longer
 * ({@link #effort}). R2.8: a block that can hold water holds it only where a water source already is,
 * never because the template was cut from under the sea.
 */
public final class LevelConstruction implements ConstructionWorld {

    private static final List<TagKey<Block>> NATURAL = List.of(BlockTags.DIRT, BlockTags.SAND,
            BlockTags.BASE_STONE_OVERWORLD, BlockTags.LEAVES, BlockTags.SNOW, BlockTags.TERRACOTTA);

    /** A trunk is followed up this many blocks looking for its leaves. */
    private static final int MAX_TRUNK = 32;
    /** Block hardness worth one more builder turn, and the most turns a block takes. */
    private static final float HARDNESS_PER_TURN = 2.5F;
    private static final int MOST_EFFORT = 4;
    private static final int PARTICLES = 6;

    private final ServerLevel level;
    private final TemplateBlueprints blueprints;
    private final Map<Placement.Kind, BiFunction<BlockPos, BlockState, Result>> byKind;
    /** The blocks of the building an improvement takes the place of: they too may go. */
    private final Map<BlockPos, Block> replaced;

    public LevelConstruction(ServerLevel level, TemplateBlueprints blueprints) {
        this(level, blueprints, Map.of());
    }

    private LevelConstruction(ServerLevel level, TemplateBlueprints blueprints, Map<BlockPos, Block> replaced) {
        this.level = level;
        this.blueprints = blueprints;
        this.replaced = replaced;
        this.byKind = Map.of(
                Placement.Kind.FILL, (pos, unused) -> fill(pos, Blocks.DIRT.defaultBlockState()),
                Placement.Kind.FOUNDATION, (pos, unused) -> fill(pos, Blocks.COBBLESTONE.defaultBlockState()),
                Placement.Kind.AIR, (pos, unused) -> clear(pos),
                Placement.Kind.SOLID, this::build,
                Placement.Kind.DETAIL, this::build);
    }

    /**
     * The same builder at an improvement: besides what nobody built, it may take out of the way the
     * blocks of the building it replaces, where they are still what that building put there (a
     * player's chest in its place is left alone, like anything else). Without the old building's
     * template nothing more may go.
     */
    public LevelConstruction replacing(Construction.Replaced old) {
        return replacing(List.of(old));
    }

    /**
     * As above, for every building a work takes down (the one improved and the neighbours joined to
     * it, or the one demolished), and the workstations the village set in them ({@link Fittings}).
     */
    public LevelConstruction replacing(List<Construction.Replaced> olds) {
        var own = new HashMap<BlockPos, Block>();
        for (var old : olds) {
            blueprints.find(old.blueprint()).ifPresent(loaded -> loaded.blueprint().placements().stream()
                    .filter(placement -> placement.kind().builds())
                    .forEach(placement -> {
                        var at = Orientation.place(old.lot(), loaded.blueprint(), old.rotation(), placement);
                        own.put(new BlockPos(at.x(), at.y(), at.z()), loaded.palette().get(placement.state()).getBlock());
                    }));
            // What the village set in it (its hall's workstations) is in the way like the building itself.
            blueprints.find(old.blueprint()).ifPresent(loaded -> own.putAll(Fittings.stationsIn(level, old.lot(),
                    loaded.blueprint().height())));
        }
        return new LevelConstruction(level, blueprints, Map.copyOf(own));
    }

    /** Turns a block takes: one, two for the hard ones (deepslate, iron), up to four (obsidian). */
    @Override
    public int effort(Blueprint blueprint, Placement placement) {
        if (!placement.kind().builds()) {
            return 1;
        }
        return blueprints.find(blueprint.id())
                .map(loaded -> loaded.palette().get(placement.state()))
                .map(state -> 1 + (int) Math.min(MOST_EFFORT - 1, Math.max(0, state.getBlock().defaultDestroyTime()) / HARDNESS_PER_TURN))
                .orElse(1);
    }

    @Override
    public Result place(Position at, Blueprint blueprint, Placement placement, int rotation) {
        var pos = new BlockPos(at.x(), at.y(), at.z());
        if (!level.isLoaded(pos) || !level.getGameRules().get(GameRules.MOB_GRIEFING)) {
            return Result.UNLOADED;
        }
        var target = placement.kind().builds()
                ? blueprints.find(blueprint.id()).map(loaded -> loaded.palette().get(placement.state()))
                        .map(state -> turned(state, rotation))
                        .orElse(null)
                : null;
        if (placement.kind().builds() && target == null) {
            return Result.SKIPPED;
        }
        return byKind.get(placement.kind()).apply(pos, target);
    }

    /**
     * Whether {@link #place} would change something at {@code at} now (what it would answer
     * {@link Result#PLACED}): a step still to do. An unloaded spot counts as to do, for later.
     */
    public boolean pending(Position at, Blueprint blueprint, Placement placement, int rotation) {
        var pos = new BlockPos(at.x(), at.y(), at.z());
        if (!level.isLoaded(pos)) {
            return true;
        }
        var current = level.getBlockState(pos);
        return switch (placement.kind()) {
            case FILL, FOUNDATION -> current.isAir() || current.canBeReplaced();
            case AIR -> !current.isAir() && isClearable(pos, current);
            case SOLID, DETAIL -> blueprints.find(blueprint.id())
                    .map(loaded -> wetted(turned(loaded.palette().get(placement.state()), rotation), current))
                    .filter(target -> !current.equals(target))
                    .map(target -> current.isAir() || isClearable(pos, current))
                    .orElse(false);
        };
    }

    private Result fill(BlockPos pos, BlockState with) {
        var current = level.getBlockState(pos);
        return current.isAir() || current.canBeReplaced() ? set(pos, with) : Result.UNCHANGED;
    }

    private Result clear(BlockPos pos) {
        var current = level.getBlockState(pos);
        if (current.isAir()) {
            return Result.UNCHANGED;
        }
        return isClearable(pos, current) ? replace(pos, current, Blocks.AIR.defaultBlockState()) : Result.SKIPPED;
    }

    private Result build(BlockPos pos, BlockState wanted) {
        var current = level.getBlockState(pos);
        var target = wetted(wanted, current);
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
        var before = level.getBlockState(pos);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        show(pos, before, state);
        return Result.PLACED;
    }

    /** The block heard and seen as it goes in (its place sound, a puff of it) or comes out (as if broken). */
    private void show(BlockPos pos, BlockState before, BlockState after) {
        if (after.isAir()) {
            if (!before.isAir() && before.getFluidState().isEmpty()) {
                level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(before));
            }
            return;
        }
        var sound = soundOf(after);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, after), pos.getX() + 0.5, pos.getY() + 0.5,
                pos.getZ() + 0.5, PARTICLES, 0.3, 0.3, 0.3, 0.0);
    }

    /**
     * The block's sound. NeoForge deprecates the level-free {@code getSoundType()} for an overload
     * Fabric lacks; this shared code keeps the vanilla call here only, as {@link #turned} does.
     */
    @SuppressWarnings("deprecation")
    private static net.minecraft.world.level.block.SoundType soundOf(BlockState state) {
        return state.getSoundType();
    }

    /** R2.8: waterlogged where a water source already is, and only there. */
    private static BlockState wetted(BlockState state, BlockState current) {
        if (!state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            return state;
        }
        boolean source = current.getFluidState().is(FluidTags.WATER) && current.getFluidState().isSource();
        return state.setValue(BlockStateProperties.WATERLOGGED, source);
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
        return state.canBeReplaced() || NATURAL.stream().anyMatch(state::is) || isWildLog(pos, state)
                || state.is(replaced.get(pos));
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
