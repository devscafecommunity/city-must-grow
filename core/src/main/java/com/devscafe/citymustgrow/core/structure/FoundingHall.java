package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The town hall a village is born with when the world generates it (decision
 * geracao-de-vilas): the same level-1 hall the village would raise for itself, in its
 * landscape's palette, with beds for the people it starts with. A function of the landscape and
 * the seed alone, so the worldgen may ask for it from any thread and always get the same hall.
 */
public final class FoundingHall {

    /** The beds in the hall. */
    public static final int BEDS = 4;
    /**
     * The people a generated village starts with: more than the hall has beds. Those without one
     * camp till the first houses go up (the founding boom, decision geracao-de-vilas §10); a village
     * of ten has the hands to build them, and to spare some for its guards.
     */
    public static final int FOUNDERS = 10;
    /** The sizes the level-1 hall takes (town_hall.json), walls and eaves included. */
    static final int MIN_WIDTH = 13;
    static final int MAX_WIDTH = 15;
    static final int MIN_DEPTH = 11;
    static final int MAX_DEPTH = 13;
    private static final int LEVEL = 1;
    /** No bell stands this near the door, in the way in. */
    private static final int CLEAR_OF_DOOR = 2;

    /** A cell of the hall's grid. */
    public record Spot(int x, int y, int z) {
    }

    private FoundingHall() {
    }

    /**
     * The halls a landscape's villages are born with: a few designs, each drawn once and kept, so a
     * village is placed by a cheap draw among them (the game looks for villages on the server
     * thread, for a map or {@code /locate}, through hundreds of chunks).
     */
    public static final int DESIGNS = 8;
    private static final long SPREAD = 0x9E3779B97F4A7C15L;
    private static final Map<Landscape, List<StructureRecipe>> KEPT = new EnumMap<>(Landscape.class);

    /** The hall's recipe for a village of {@code landscape} drawn by {@code seed}; empty if none can be made. */
    public static Optional<StructureRecipe> recipe(Landscape landscape, long seed) {
        var designs = designs(landscape);
        return designs.isEmpty() ? Optional.empty() : Optional.of(designs.get((int) Math.floorMod(seed, (long) designs.size())));
    }

    /** The designs of {@code landscape}'s halls, drawn the first time they are asked for. */
    public static List<StructureRecipe> designs(Landscape landscape) {
        synchronized (KEPT) {
            return KEPT.computeIfAbsent(landscape, kin -> java.util.stream.LongStream.range(0, DESIGNS)
                    .mapToObj(design -> Structures.design(new Brief(HallGenerator.TYPE, 1, BEDS, MIN_WIDTH, MAX_WIDTH,
                            MIN_DEPTH, MAX_DEPTH, Palettes.forVillage(kin, LEVEL), Long.MAX_VALUE, (design + 1) * SPREAD)))
                    .flatMap(Optional::stream)
                    .distinct()
                    .toList());
        }
    }

    /**
     * Where the village's bell hangs: in the hall's belfry if the generator drew one; else on the
     * floor inside, as near the middle of the hall as there is a free cell clear of the door (a
     * flat-roofed hall has no belfry). The village is found by its bell, so every hall has one.
     */
    public static Optional<Spot> bell(StructurePlan plan) {
        var grid = plan.grid();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.role(x, y, z) == Role.BELL) {
                        return Optional.of(new Spot(x, y, z));
                    }
                }
            }
        }
        var doors = plan.anchors(Anchor.Kind.ENTRANCE);
        double middleX = (grid.width() - 1) / 2.0;
        double middleZ = (grid.depth() - 1) / 2.0;
        return Indoors.of(plan).stream()
                .filter(cell -> cell.y() >= 1 && grid.role(cell.x(), cell.y(), cell.z()) == Role.CLEAR
                        && grid.role(cell.x(), cell.y() - 1, cell.z()).built())
                .filter(cell -> doors.stream().noneMatch(door -> Math.abs(door.x() - cell.x()) <= CLEAR_OF_DOOR
                        && Math.abs(door.z() - cell.z()) <= CLEAR_OF_DOOR))
                .min(Comparator.comparingInt(Indoors.Cell::y)
                        .thenComparingDouble((Indoors.Cell cell) -> Math.hypot(cell.x() - middleX, cell.z() - middleZ))
                        .thenComparingInt(Indoors.Cell::z).thenComparingInt(Indoors.Cell::x))
                .map(cell -> new Spot(cell.x(), cell.y(), cell.z()));
    }
}
