package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/** In-memory forest, fields and worker body: the worker walks {@link #SPEED} blocks per step. */
final class FakeWorld implements Forest, Fields, Rock, WorkerBody {

    static final int SPEED = 4;
    static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    static final ResourceId WHEAT = ResourceId.parse("wheat");
    static final ResourceId COBBLESTONE = ResourceId.parse("cobblestone");

    final Set<Position> logs = new HashSet<>();
    final List<Tree> trees = new ArrayList<>();
    final List<Tree> replanted = new ArrayList<>();
    final Set<Position> ripeCrops = new HashSet<>();
    final List<Position> harvested = new ArrayList<>();
    final Set<Position> bareFarmland = new HashSet<>();
    final Map<Position, ResourceId> sown = new java.util.TreeMap<>(
            Comparator.comparing(Position::x).thenComparing(Position::y).thenComparing(Position::z));
    final Set<Position> rock = new HashSet<>();
    /** Positions the worker cannot get closer to than {@link #SPEED} + 1 blocks. */
    final Set<Position> unreachable = new HashSet<>();
    int searches;
    boolean stuck;
    Position position;

    FakeWorld(Position start) {
        position = start;
    }

    Tree plantTree(int x, int z, int height) {
        var trunk = new ArrayList<Position>();
        for (int y = 0; y < height; y++) {
            trunk.add(new Position(x, 64 + y, z));
        }
        logs.addAll(trunk);
        var tree = new Tree(trunk.getFirst(), trunk, OAK_LOG);
        trees.add(tree);
        return tree;
    }

    Position ripenCrop(int x, int z) {
        var crop = new Position(x, 64, z);
        ripeCrops.add(crop);
        return crop;
    }

    // ---- Forest ---------------------------------------------------------------------------

    @Override
    public Stream<Tree> treesNear(Position around, int radius) {
        searches++;
        return trees.stream()
                .filter(tree -> tree.logs().stream().anyMatch(logs::contains))
                .filter(tree -> tree.base().horizontalDistanceSquared(around) <= (long) radius * radius)
                .sorted(Comparator.comparingLong(tree -> tree.base().horizontalDistanceSquared(around)))
                .map(tree -> new Tree(tree.base(), tree.logs().stream().filter(logs::contains).toList(), tree.wood()));
    }

    @Override
    public Optional<ResourceId> fell(Position log) {
        return logs.remove(log) ? Optional.of(OAK_LOG) : Optional.empty();
    }

    @Override
    public void replant(Tree tree) {
        replanted.add(tree);
    }

    // ---- Fields ---------------------------------------------------------------------------

    @Override
    public Stream<Position> ripeCropsNear(Position around, int radius) {
        searches++;
        return ripeCrops.stream()
                .filter(crop -> crop.horizontalDistanceSquared(around) <= (long) radius * radius)
                .sorted(Comparator.comparingLong((Position crop) -> crop.horizontalDistanceSquared(around))
                        .thenComparing(Position::x).thenComparing(Position::z));
    }

    @Override
    public Map<ResourceId, Integer> harvest(Position crop) {
        if (!ripeCrops.remove(crop)) {
            return Map.of();
        }
        harvested.add(crop);
        return Map.of(WHEAT, 1);
    }

    @Override
    public Stream<Position> bareFarmlandNear(Position around, int radius) {
        return bareFarmland.stream()
                .filter(land -> land.horizontalDistanceSquared(around) <= (long) radius * radius)
                .sorted(Comparator.comparingLong((Position land) -> land.horizontalDistanceSquared(around))
                        .thenComparing(Position::x).thenComparing(Position::z));
    }

    @Override
    public boolean sow(Position farmland, ResourceId seed) {
        if (!bareFarmland.remove(farmland)) {
            return false;
        }
        sown.put(farmland, seed);
        return true;
    }

    // ---- Rock -----------------------------------------------------------------------------

    @Override
    public Stream<Position> minableRockNear(Position around, int radius) {
        searches++;
        return rock.stream()
                .filter(block -> block.horizontalDistanceSquared(around) <= (long) radius * radius)
                .sorted(Comparator.comparingLong((Position block) -> block.horizontalDistanceSquared(around))
                        .thenComparing(Position::x).thenComparing(Position::z).thenComparing(Position::y));
    }

    @Override
    public Map<ResourceId, Integer> mine(Position block) {
        return rock.remove(block) ? Map.of(COBBLESTONE, 1) : Map.of();
    }

    // ---- WorkerBody -----------------------------------------------------------------------

    @Override
    public Position position() {
        return position;
    }

    @Override
    public void walkTo(Position target) {
        if (stuck) {
            return;
        }
        int keepAway = unreachable.contains(target) ? SPEED + 1 : 0;
        int dx = target.x() - position.x();
        int dz = target.z() - position.z();
        position = new Position(
                position.x() + Integer.signum(dx) * Math.max(0, Math.min(SPEED, Math.abs(dx) - keepAway)),
                target.y(),
                position.z() + Integer.signum(dz) * Math.max(0, Math.min(SPEED, Math.abs(dz) - keepAway)));
    }

    @Override
    public boolean isNear(Position target, double distance) {
        return position.distanceSquared(target) <= distance * distance;
    }
}
