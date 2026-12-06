package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/**
 * Woodcutting: fell natural trees log by log (top first), then replant. The woods are never
 * cleared (R1.8): the {@link #KEEP_STANDING} trees farthest from home within the search radius are
 * always left standing, so a tree is offered only while that many others stand beyond it.
 */
public final class TreeFelling implements WorkSource {

    /** Trees that always stay standing within the woodcutter's reach. */
    public static final int KEEP_STANDING = 2;

    private final Forest forest;
    private final int keepStanding;

    public TreeFelling(Forest forest) {
        this(forest, KEEP_STANDING);
    }

    public TreeFelling(Forest forest, int keepStanding) {
        this.forest = forest;
        this.keepStanding = keepStanding;
    }

    @Override
    public Stream<Worksite> worksitesNear(Position around, int radius) {
        var trees = forest.treesNear(around, radius).iterator();
        var ahead = new ArrayDeque<Tree>();
        Iterator<Tree> felling = new Iterator<>() {
            @Override
            public boolean hasNext() {
                while (ahead.size() <= keepStanding && trees.hasNext()) {
                    ahead.add(trees.next());
                }
                return ahead.size() > keepStanding;
            }

            @Override
            public Tree next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return ahead.poll();
            }
        };
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(felling, Spliterator.ORDERED), false)
                .map(TreeSite::new);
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
