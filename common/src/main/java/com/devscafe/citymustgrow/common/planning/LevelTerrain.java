package com.devscafe.citymustgrow.common.planning;

import com.devscafe.citymustgrow.api.ClaimArea;
import com.devscafe.citymustgrow.api.ClaimKind;
import com.devscafe.citymustgrow.api.Claims;
import com.devscafe.citymustgrow.common.work.StreetsSavedData;
import com.devscafe.citymustgrow.core.planning.Terrain;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The ground of a {@link ServerLevel} as {@link Terrain}. The top of a column is the highest
 * motion-blocking block ignoring leaves (grass and flowers do not count, tree trunks and buildings
 * do). Natural ground is buildable; water is water; lava is lava (no lot near it, R2.3); a village
 * path or road is a way (lots beside it are preferred, R2.4), and so is its paved main street
 * ({@link StreetsSavedData}); everything else (logs, planks, player
 * builds) and unloaded columns are blocked. So is ground inside a vanilla
 * structure that is not a village, and ground a claim check protects.
 */
public final class LevelTerrain implements Terrain {

    private static final List<TagKey<Block>> NATURAL_GROUND = List.of(
            BlockTags.DIRT, BlockTags.SAND, BlockTags.BASE_STONE_OVERWORLD, BlockTags.TERRACOTTA,
            BlockTags.SNOW, BlockTags.ICE);

    /** What village streets are made of: vanilla's paths and the footpaths this mod lays. */
    private static final List<Block> WAYS = List.of(Blocks.DIRT_PATH);

    private final ServerLevel level;
    private final StreetsSavedData streets;

    public LevelTerrain(ServerLevel level) {
        this.level = level;
        this.streets = StreetsSavedData.of(level);
    }

    @Override
    public Column column(int x, int z) {
        var surface = new BlockPos(x, 0, z);
        if (!level.isLoaded(surface)) {
            return new Column(level.getMinY(), Surface.BLOCKED);
        }
        var top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, surface).below();
        var state = level.getBlockState(top);
        if (othersOwn(top)) {
            return new Column(top.getY(), Surface.BLOCKED);
        }
        // A village's paved street is gravel or cobbles to look at: it remembers which are its street.
        if (streets.isStreet(top) && StreetsSavedData.isPaving(state)) {
            return new Column(top.getY(), Surface.WAY);
        }
        return new Column(top.getY(), surfaceOf(state));
    }

    /**
     * Ground that is not the village's to build on: part of a vanilla structure other than a
     * village (a temple, a mine, an ancient city...), or a place a claim check protects.
     */
    private boolean othersOwn(BlockPos pos) {
        var structure = level.structureManager().getStructureWithPieceAt(pos,
                holder -> !holder.is(StructureTags.VILLAGE));
        if (structure.isValid()) {
            return true;
        }
        return !Claims.allowed(ClaimKind.BUILD_LOT,
                ClaimArea.block(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()));
    }

    private static Surface surfaceOf(BlockState state) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            return Surface.WATER;
        }
        if (state.getFluidState().is(FluidTags.LAVA)) {
            return Surface.LAVA;
        }
        if (WAYS.stream().anyMatch(state::is)) {
            return Surface.WAY;
        }
        boolean natural = state.is(Blocks.GRAVEL) || NATURAL_GROUND.stream().anyMatch(state::is);
        return natural && state.getFluidState().isEmpty() ? Surface.BUILDABLE : Surface.BLOCKED;
    }
}
