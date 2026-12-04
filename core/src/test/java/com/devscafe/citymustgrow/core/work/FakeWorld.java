package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** In-memory forest and worker body: the worker walks {@link #SPEED} blocks per step. */
final class FakeWorld implements Forest, WorkerBody {

    static final int SPEED = 4;
    static final ResourceId OAK_LOG = ResourceId.parse("oak_log");

    final Set<Position> logs = new HashSet<>();
    final List<Tree> trees = new ArrayList<>();
    final List<Tree> replanted = new ArrayList<>();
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

    // ---- Forest ---------------------------------------------------------------------------

    @Override
    public Optional<Tree> findTree(Position around, int radius) {
        searches++;
        return trees.stream()
                .filter(tree -> tree.logs().stream().anyMatch(logs::contains))
                .filter(tree -> tree.base().horizontalDistanceSquared(around) <= (long) radius * radius)
                .min(Comparator.comparingLong(tree -> tree.base().horizontalDistanceSquared(around)))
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
        position = new Position(
                position.x() + Integer.signum(target.x() - position.x()) * Math.min(SPEED, Math.abs(target.x() - position.x())),
                target.y(),
                position.z() + Integer.signum(target.z() - position.z()) * Math.min(SPEED, Math.abs(target.z() - position.z())));
    }

    @Override
    public boolean isNear(Position target, double distance) {
        return position.horizontalDistanceSquared(target) <= distance * distance;
    }
}
