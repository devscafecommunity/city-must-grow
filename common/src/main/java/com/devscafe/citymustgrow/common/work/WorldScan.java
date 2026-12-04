package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;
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

    /** Loaded block columns within {@code radius} blocks of {@code center} (unordered). */
    static Stream<BlockPos> columnsAround(ServerLevel level, BlockPos center, int radius) {
        return IntStream.rangeClosed(-radius, radius).boxed()
                .flatMap(dx -> IntStream.rangeClosed(-radius, radius).mapToObj(dz -> center.offset(dx, 0, dz)))
                .filter(column -> column.distSqr(center) <= (double) radius * radius)
                .filter(level::isLoaded);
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
