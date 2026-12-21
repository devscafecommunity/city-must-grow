package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The bandits' hideout as built (decision bandidos-e-desvantagem §4): a shack of
 * {@code width × depth} with log corners, plank walls, a slab roof and a doorway two blocks high in
 * the middle of its south wall; inside, a chest with the loot and a straw bed against the north
 * wall; outside the door, a campfire. Its wood is its landscape's. Drawn from a seed, the same every
 * time; the adapter only lays its parts as blocks ({@code x} east, {@code y} up, {@code z} south,
 * from its north-west corner at floor level).
 *
 * @param width  east to west, walls included
 * @param depth  north to south, walls included (the campfire stands two blocks past it)
 * @param wood   the wood it is built of
 * @param blocks every block of it
 */
public record HutPlan(int width, int depth, Wood wood, List<Block> blocks) {

    /** The walls stand this high, roof not counted. */
    public static final int WALL_HEIGHT = 3;
    static final int MIN_WIDTH = 5;
    static final int MAX_WIDTH = 7;
    static final int MIN_DEPTH = 5;
    static final int MAX_DEPTH = 6;

    /** What a block of the hut is. */
    public enum Part { FLOOR, LOG, PLANK, ROOF, AIR, CHEST, STRAW, CAMPFIRE }

    /** The woods a hut is built of. */
    public enum Wood { OAK, SPRUCE, DARK_OAK, ACACIA, JUNGLE, BIRCH }

    /** One block: where, and what. */
    public record Block(int x, int y, int z, Part part) {
    }

    public HutPlan {
        blocks = List.copyOf(blocks);
    }

    /** The hut of {@code seed} in {@code landscape}. */
    public static HutPlan of(long seed, Landscape landscape) {
        var random = SimRandom.seeded(seed);
        int width = MIN_WIDTH + random.nextInt(MAX_WIDTH - MIN_WIDTH + 1);
        int depth = MIN_DEPTH + random.nextInt(MAX_DEPTH - MIN_DEPTH + 1);
        int door = width / 2;
        var blocks = new ArrayList<Block>();
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < depth; z++) {
                blocks.add(new Block(x, 0, z, Part.FLOOR));
                for (int y = 1; y <= WALL_HEIGHT; y++) {
                    blocks.add(new Block(x, y, z, wall(x, y, z, width, depth, door)));
                }
                blocks.add(new Block(x, WALL_HEIGHT + 1, z, Part.ROOF));
            }
        }
        blocks.add(new Block(1, 1, 1, Part.CHEST));
        blocks.add(new Block(width - 2, 1, 1, Part.STRAW));
        blocks.add(new Block(door, 1, depth + 1, Part.CAMPFIRE));
        // The last word for a column is the last block laid in it: chest and straw over the inside air.
        return new HutPlan(width, depth, wood(landscape), blocks);
    }

    private static Part wall(int x, int y, int z, int width, int depth, int door) {
        boolean edgeX = x == 0 || x == width - 1;
        boolean edgeZ = z == 0 || z == depth - 1;
        if (edgeX && edgeZ) {
            return Part.LOG;
        }
        boolean doorway = z == depth - 1 && x == door && y <= 2;
        return (edgeX || edgeZ) && !doorway ? Part.PLANK : Part.AIR;
    }

    /** The wood of huts in {@code landscape}. */
    public static Wood wood(Landscape landscape) {
        return switch (landscape) {
            case TAIGA, SNOWY, MOUNTAIN -> Wood.SPRUCE;
            case FOREST, SWAMP -> Wood.DARK_OAK;
            case DESERT, SAVANNA, BADLANDS -> Wood.ACACIA;
            case JUNGLE -> Wood.JUNGLE;
            case CHERRY -> Wood.BIRCH;
            case PLAINS, COAST -> Wood.OAK;
        };
    }

    /** What finally stands at ({@code x}, {@code y}, {@code z}), if the hut has anything there. */
    public Optional<Part> at(int x, int y, int z) {
        Optional<Part> found = Optional.empty();
        for (var block : blocks) {
            if (block.x() == x && block.y() == y && block.z() == z) {
                found = Optional.of(block.part());
            }
        }
        return found;
    }

    /** Where the chief stands guard: in the doorway, inside. */
    public Block post() {
        return new Block(width / 2, 1, depth - 2, Part.AIR);
    }
}
