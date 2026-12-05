package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageTier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The wall the cartographer raises round a village that has its town hall: a ring
 * {@link #MARGIN} blocks outside every lot and the plaza, with an open gateway
 * {@link #GATE_WIDTH} wide in the middle of each side (villagers cannot open gates) and wherever a
 * way crosses it. It grows sturdier with the village: a palisade of fences, then a cobblestone
 * wall, then a stone brick wall two blocks high. A village waits for the material of its tier
 * rather than mixing them. A village too spread out ({@link #MAX_PERIMETER}) is not walled.
 */
public final class Walls {

    public static final int MARGIN = 6;
    public static final int GATE_WIDTH = 3;
    /** The plaza around the center counts as part of the village. */
    public static final int PLAZA = 4;
    public static final int MAX_PERIMETER = 480;
    /** The cartographer builds in daylight (time of day), and goes home at dusk. */
    public static final long WORK_STARTS = 1_000;
    public static final long WORK_ENDS = 11_000;

    public enum Style {
        /** An oak fence, one high: a log a column. */
        PALISADE(1),
        /** A cobblestone wall, one high: a cobblestone a column. */
        STONE(1),
        /** A stone brick wall, two high: two stones a column. */
        BRICK(2);

        private final int height;

        Style(int height) {
            this.height = height;
        }

        public int height() {
            return height;
        }
    }

    private static final List<ResourceId> LOGS = List.of("oak", "spruce", "birch", "dark_oak", "acacia", "jungle",
            "cherry", "mangrove").stream().map(wood -> ResourceId.parse(wood + "_log")).toList();
    private static final List<ResourceId> STONES = List.of(ResourceId.parse("cobblestone"));
    private static final List<ResourceId> BRICKS = List.of(ResourceId.parse("stone_bricks"), ResourceId.parse("stone"),
            ResourceId.parse("cobblestone"));

    private Walls() {
    }

    /** The wall a village of this tier builds; none before its town hall. */
    public static Optional<Style> styleFor(int tier) {
        if (tier < VillageTier.VILLAGE) {
            return Optional.empty();
        }
        if (tier >= VillageTier.CITY) {
            return Optional.of(Style.BRICK);
        }
        return Optional.of(tier >= VillageTier.TOWN ? Style.STONE : Style.PALISADE);
    }

    public static boolean isWorkingHours(long dayTime) {
        long time = Math.floorMod(dayTime, 24_000L);
        return time >= WORK_STARTS && time < WORK_ENDS;
    }

    /**
     * The columns of the wall round the lots and the plaza around {@code center} (y 0: the ground
     * decides the height), going round the ring, gateways left out. Empty if the ring would be
     * longer than {@link #MAX_PERIMETER}.
     */
    public static List<Position> ring(List<Lot> lots, Position center) {
        int minX = center.x() - PLAZA;
        int maxX = center.x() + PLAZA;
        int minZ = center.z() - PLAZA;
        int maxZ = center.z() + PLAZA;
        for (var lot : lots) {
            minX = Math.min(minX, lot.origin().x());
            maxX = Math.max(maxX, lot.maxX());
            minZ = Math.min(minZ, lot.origin().z());
            maxZ = Math.max(maxZ, lot.maxZ());
        }
        minX -= MARGIN;
        maxX += MARGIN;
        minZ -= MARGIN;
        maxZ += MARGIN;
        if (2L * (maxX - minX) + 2L * (maxZ - minZ) > MAX_PERIMETER) {
            return List.of();
        }
        int midX = (minX + maxX) / 2;
        int midZ = (minZ + maxZ) / 2;
        var columns = new ArrayList<Position>();
        for (int x = minX; x < maxX; x++) {
            add(columns, x, minZ, !gate(x, midX));
        }
        for (int z = minZ; z < maxZ; z++) {
            add(columns, maxX, z, !gate(z, midZ));
        }
        for (int x = maxX; x > minX; x--) {
            add(columns, x, maxZ, !gate(x, midX));
        }
        for (int z = maxZ; z > minZ; z--) {
            add(columns, minX, z, !gate(z, midZ));
        }
        return List.copyOf(columns);
    }

    /** The bill for one column of wall, if the stock can pay it. */
    public static Optional<Map<ResourceId, Long>> cost(Style style, Stockpile stock) {
        var kinds = switch (style) {
            case PALISADE -> LOGS;
            case STONE -> STONES;
            case BRICK -> BRICKS;
        };
        long amount = style.height();
        return kinds.stream().filter(item -> stock.amount(item) >= amount).findFirst()
                .map(item -> Map.of(item, amount));
    }

    /** Takes one column's bill from the stock; false (nothing taken) if it cannot pay. */
    public static boolean pay(Style style, Stockpile stock) {
        var bill = cost(style, stock);
        bill.ifPresent(items -> items.forEach(stock::withdrawUpTo));
        return bill.isPresent();
    }

    private static boolean gate(int along, int middle) {
        return Math.abs(along - middle) <= GATE_WIDTH / 2;
    }

    private static void add(List<Position> columns, int x, int z, boolean wall) {
        if (wall) {
            columns.add(new Position(x, 0, z));
        }
    }
}
