package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.common.defense.StrategistTableBlocks;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the village sets in a building of its own accord, besides what the building's blueprint
 * puts there: the workstations of the trades that run it ({@link TownHall#furnish}: lectern,
 * cartography table, brewing stand, the strategist's table, the village board) and the bell it
 * moved in. They are the building's: when it comes down, or an improvement takes its place, they go
 * with it (playtest: a town hall taken down for the manor left its workstations standing, and its
 * lot, free in the plan, was never built on again). The village's own bell and chest, where they
 * are now (its center, its warehouse), are never fittings to take: they move with the hall
 * ({@link TownHall#moveBellInto}).
 */
public final class Fittings {

    private Fittings() {
    }

    /** The workstations the village sets in its town hall (the strategist's table and the board once registered). */
    static List<Block> stations() {
        var stations = new ArrayList<Block>(List.of(Blocks.LECTERN, Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND));
        if (StrategistTableBlocks.bound()) {
            stations.add(StrategistTableBlocks.block());
        }
        if (VillageBoardBlocks.bound()) {
            stations.add(VillageBoardBlocks.block());
        }
        return stations;
    }

    /** Whether {@code state} is a workstation the village sets in its buildings. */
    public static boolean isStation(BlockState state) {
        return stations().stream().anyMatch(state::is);
    }

    /**
     * The workstations standing in the building on {@code lot}, up to {@code height} above its
     * ground: what a builder working where it stands may take out of its way like the building's
     * own blocks (the bell is left to move with the hall).
     */
    public static Map<BlockPos, Block> stationsIn(ServerLevel level, Lot lot, int height) {
        var found = new LinkedHashMap<BlockPos, Block>();
        for (var at : box(lot, height)) {
            if (!level.isLoaded(at)) {
                continue;
            }
            var state = level.getBlockState(at);
            if (isStation(state)) {
                found.put(at.immutable(), state.getBlock());
            }
        }
        return found;
    }

    /**
     * Carries the fittings out of the building that stood on {@code lot} (up to {@code height}
     * above its ground), but where {@code kept} holds (the ground of the building that takes its
     * place): its workstations, and any bell that is not the village's own. Seen and heard going,
     * as the builder takes blocks out. How many went.
     */
    public static int carryOut(ServerLevel level, Village village, Lot lot, int height, Predicate<BlockPos> kept) {
        var center = village.site().center();
        var bell = new BlockPos(center.x(), center.y(), center.z());
        Optional<BlockPos> chest = village.storehouse().map(found -> pos(found.chest()));
        int gone = 0;
        for (var at : box(lot, height)) {
            if (!level.isLoaded(at) || kept.test(at) || at.equals(bell) || chest.filter(at::equals).isPresent()) {
                continue;
            }
            var state = level.getBlockState(at);
            if (isStation(state) || state.is(Blocks.BELL)) {
                level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, at, Block.getId(state));
                level.setBlock(at.immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                gone++;
            }
        }
        return gone;
    }

    /** Whether {@code at} is on {@code lot}'s columns. */
    public static boolean on(Lot lot, BlockPos at) {
        return at.getX() >= lot.origin().x() && at.getX() <= lot.maxX() && at.getZ() >= lot.origin().z() && at.getZ() <= lot.maxZ();
    }

    /**
     * A work is done: the fittings of every building it took down go with them. A demolition's
     * building is gone whole; an improvement's (and the neighbours it joined) only past the ground
     * of the building that took their place, whose own fittings stay or are set anew. How many went.
     */
    public static int afterWork(ServerLevel level, Village village, Construction work, TemplateBlueprints blueprints) {
        var olds = work.demolition() ? List.of(new Construction.Replaced(work.lot(), work.blueprint(), work.rotation()))
                : work.takesDown();
        Predicate<BlockPos> kept = work.demolition() ? at -> false : at -> on(work.lot(), at);
        int gone = 0;
        for (var old : olds) {
            int height = blueprints.find(old.blueprint()).map(found -> found.blueprint().height()).orElse(DEFAULT_HEIGHT);
            gone += carryOut(level, village, old.lot(), height, kept);
        }
        return gone;
    }

    /** How high a building whose blueprint cannot be read is looked through. */
    private static final int DEFAULT_HEIGHT = 8;

    private static Iterable<BlockPos> box(Lot lot, int height) {
        return BlockPos.betweenClosed(lot.origin().x(), lot.origin().y() + 1, lot.origin().z(), lot.maxX(),
                lot.origin().y() + Math.max(1, height), lot.maxZ());
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }
}
