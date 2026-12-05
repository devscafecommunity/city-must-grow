package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Port: the ground a {@link Mining miner} digs into, as far as the mine needs to know it. */
public interface Underground {

    /** What a block of the mine's plan is. */
    enum Kind {
        /** Nothing to dig (open air, or dug already). */
        OPEN,
        /** Stone, ore or soil: dug out. */
        MINABLE,
        /** Water, lava, sand or gravel that would fall, bedrock, or something built: the mine ends here. */
        BLOCKED
    }

    Kind kind(Position block);

    /**
     * Whether digging {@code block} would open the mine onto danger: water or lava beside it, or a
     * cave (dark air that is not the mine's own, {@code mine}).
     */
    boolean dangerBeside(Position block, Set<Position> mine);

    /** Digs the block out; what it yields (nothing if it could not). */
    Map<ResourceId, Integer> dig(Position block);

    /** Lights the mine at the feet position (a torch on its floor), if it is dark there. */
    void light(Position feet);

    /**
     * Where a mine can start: a spot people can stand on, on natural ground, at least
     * {@code minDistance} from {@code center} and within {@code radius}, nearest first.
     */
    Optional<Position> entrance(Position center, int minDistance, int radius);
}
