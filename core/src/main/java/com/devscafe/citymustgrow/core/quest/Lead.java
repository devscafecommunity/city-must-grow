package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Objects;

/**
 * A trouble or a chance the world round a village holds, as the server read it (decision missoes
 * §11): what the errands are born of. No errand is born of nothing: each needs its lead.
 */
public sealed interface Lead {

    /** A bandits' hideout on its site at {@code site}, not cleared, {@code distance} blocks from the village. */
    record Hideout(Position site, int distance) implements Lead {
        public Hideout {
            Objects.requireNonNull(site, "site");
        }
    }

    /** The village was raided by bandits on {@code day}. */
    record Raided(long day) implements Lead {
    }

    /** The village's watch saw {@code foes} foes come in its last days. */
    record Sighted(long foes) implements Lead {
    }

    /** The village has been short of food {@code days} days running. */
    record Hunger(int days) implements Lead {
    }

    /** A neighbour village, {@code name}, its center at {@code center}, {@code distance} blocks off. */
    record Neighbour(String name, Position center, int distance) implements Lead {
        public Neighbour {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(center, "center");
        }
    }

    /** The village has a tavern, its bar at {@code bar}: travellers stop there and tell what they saw. */
    record Tavern(Position bar) implements Lead {
        public Tavern {
            Objects.requireNonNull(bar, "bar");
        }
    }
}
