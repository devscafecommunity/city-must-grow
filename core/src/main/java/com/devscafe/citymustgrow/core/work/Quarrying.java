package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Mining: quarry exposed rock one block at a time, never within {@link #KEEP_CLEAR_RADIUS} blocks
 * of the village center so the village's own ground is left alone.
 */
public final class Quarrying implements WorkSource {

    public static final int KEEP_CLEAR_RADIUS = 8;

    private final Rock rock;

    public Quarrying(Rock rock) {
        this.rock = rock;
    }

    @Override
    public Stream<Worksite> worksitesNear(Position around, int radius) {
        long keepClear = (long) KEEP_CLEAR_RADIUS * KEEP_CLEAR_RADIUS;
        return rock.minableRockNear(around, radius)
                .filter(block -> block.horizontalDistanceSquared(around) >= keepClear)
                .map(RockSite::new);
    }

    private final class RockSite implements Worksite {

        private final Position block;
        private boolean mined;

        RockSite(Position block) {
            this.block = block;
        }

        @Override
        public Position location() {
            return block;
        }

        @Override
        public Map<ResourceId, Integer> workOnce() {
            mined = true;
            return rock.mine(block);
        }

        @Override
        public boolean finished() {
            return mined;
        }
    }
}
