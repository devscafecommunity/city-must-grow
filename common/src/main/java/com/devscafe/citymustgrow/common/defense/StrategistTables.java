package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Finds the strategist's table in a village's land: the loaded sections within {@link #RADIUS}
 * blocks of the center (and {@link #HEIGHT} above and below) whose palette may hold the block are
 * looked through, so no placement has to be tracked (one set down by a player, a command or a
 * structure counts alike). What was found is kept for {@link #REFRESH_TICKS}.
 */
public final class StrategistTables {

    /** A table this close to the center (horizontally) is in the village's land. */
    public static final int RADIUS = 48;
    /** The garrison panel closes when the player walks this far from the table. */
    public static final double REACH = 8;
    static final int HEIGHT = 24;
    /** A minute. */
    static final long REFRESH_TICKS = 1_200;

    private record Found(Optional<BlockPos> at, long when) {
    }

    private final ServerLevel level;
    private final Map<VillageId, Found> found = new HashMap<>();

    public StrategistTables(ServerLevel level) {
        this.level = level;
    }

    /** Whether the village has a strategist's table in its land. */
    public boolean has(Village village) {
        return find(village).isPresent();
    }

    /** The village's strategist's table, if it has one (the one nearest its center). */
    public Optional<BlockPos> find(Village village) {
        long now = level.getGameTime();
        var known = found.get(village.id());
        if (known != null && now - known.when() < REFRESH_TICKS
                && known.at().map(pos -> level.getBlockState(pos).is(StrategistTableBlocks.block())).orElse(true)) {
            return known.at();
        }
        var at = look(village);
        found.put(village.id(), new Found(at, now));
        return at;
    }

    /** Forgets what was found: the next question looks again (a table just set down or broken). */
    public void forget(VillageId village) {
        found.remove(village);
    }

    private Optional<BlockPos> look(Village village) {
        if (!StrategistTableBlocks.bound()) {
            return Optional.empty();
        }
        var table = StrategistTableBlocks.block();
        var c = village.site().center();
        var center = new BlockPos(c.x(), c.y(), c.z());
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        int minSectionY = SectionPos.blockToSectionCoord(Math.max(level.getMinY(), c.y() - HEIGHT));
        int maxSectionY = SectionPos.blockToSectionCoord(Math.min(level.getMaxY(), c.y() + HEIGHT));
        for (int cx = SectionPos.blockToSectionCoord(c.x() - RADIUS); cx <= SectionPos.blockToSectionCoord(c.x() + RADIUS); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(c.z() - RADIUS); cz <= SectionPos.blockToSectionCoord(c.z() + RADIUS); cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (int sy = minSectionY; sy <= maxSectionY; sy++) {
                    int index = chunk.getSectionIndexFromSectionY(sy);
                    if (index < 0 || index >= chunk.getSections().length) {
                        continue;
                    }
                    var section = chunk.getSections()[index];
                    if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(table))) {
                        continue;
                    }
                    for (int x = 0; x < 16; x++) {
                        for (int y = 0; y < 16; y++) {
                            for (int z = 0; z < 16; z++) {
                                if (!section.getBlockState(x, y, z).is(table)) {
                                    continue;
                                }
                                var pos = new BlockPos(SectionPos.sectionToBlockCoord(cx, x), SectionPos.sectionToBlockCoord(sy, y),
                                        SectionPos.sectionToBlockCoord(cz, z));
                                double distance = horizontal(pos, center);
                                if (distance <= (double) RADIUS * RADIUS && Math.abs(pos.getY() - c.y()) <= HEIGHT
                                        && distance < bestDistance) {
                                    best = pos;
                                    bestDistance = distance;
                                }
                            }
                        }
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static double horizontal(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }
}
