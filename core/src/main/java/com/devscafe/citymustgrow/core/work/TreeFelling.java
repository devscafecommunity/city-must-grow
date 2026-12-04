package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.Map;
import java.util.stream.Stream;

/** Woodcutting: fell natural trees log by log (top first), then replant. */
public final class TreeFelling implements WorkSource {

    private final Forest forest;

    public TreeFelling(Forest forest) {
        this.forest = forest;
    }

    @Override
    public Stream<Worksite> worksitesNear(Position around, int radius) {
        return forest.treesNear(around, radius).map(TreeSite::new);
    }

    private final class TreeSite implements Worksite {

        private final Tree tree;
        private final Deque<Position> logsLeft = new ArrayDeque<>();

        TreeSite(Tree tree) {
            this.tree = tree;
            tree.logs().stream().sorted(Comparator.comparingInt(Position::y).reversed()).forEach(logsLeft::add);
        }

        @Override
        public Position location() {
            return tree.base();
        }

        @Override
        public Map<ResourceId, Integer> workOnce() {
            return forest.fell(logsLeft.poll()).map(item -> Map.of(item, 1)).orElse(Map.of());
        }

        @Override
        public boolean finished() {
            return logsLeft.isEmpty();
        }

        @Override
        public void complete() {
            forest.replant(tree);
        }
    }
}
