package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ItemLike;

/** Block scanning and conversions shared by the work adapters. Loaded chunks only. */
final class WorldScan {

    /** Vertical band scanned around a village's height: covers hills, overhangs and roofs. */
    static final int BELOW = 12;
    static final int ABOVE = 20;

    private WorldScan() {
    }

    private static final Map<Integer, List<BlockPos>> OFFSETS_BY_RADIUS = new ConcurrentHashMap<>();

    /**
     * Loaded block columns within {@code radius} blocks of {@code center}, nearest first (then by
     * x, z). Lazy: a search that stops at the first match only looks at the columns it needs.
     */
    static Stream<BlockPos> columnsByDistance(ServerLevel level, BlockPos center, int radius) {
        return OFFSETS_BY_RADIUS.computeIfAbsent(radius, WorldScan::offsetsByDistance).stream()
                .map(center::offset)
                .filter(level::isLoaded);
    }

    private static List<BlockPos> offsetsByDistance(int radius) {
        return IntStream.rangeClosed(-radius, radius).boxed()
                .flatMap(dx -> IntStream.rangeClosed(-radius, radius).mapToObj(dz -> new BlockPos(dx, 0, dz)))
                .filter(offset -> offset.distSqr(BlockPos.ZERO) <= (double) radius * radius)
                .sorted(Comparator.comparingDouble((BlockPos offset) -> offset.distSqr(BlockPos.ZERO))
                        .thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ))
                .toList();
    }

    /** The lowest block of the column's height band that matches. */
    static Optional<BlockPos> lowestInColumn(BlockPos column, Predicate<BlockPos> matches) {
        return IntStream.rangeClosed(-BELOW, ABOVE).mapToObj(column::above).filter(matches).findFirst();
    }

    static BlockPos toBlockPos(Position position) {
        return new BlockPos(position.x(), position.y(), position.z());
    }

    static ResourceId itemId(ItemLike item) {
        var key = BuiltInRegistries.ITEM.getKey(item.asItem());
        return ResourceId.of(key.getNamespace(), key.getPath());
    }
}
