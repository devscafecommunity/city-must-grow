package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.UUID;

/** An intention for one guard; the adapter turns it into targets and movement. */
public sealed interface GuardOrder {

    UUID guard();

    /** Go and fight a threat, last reported {@code at}. */
    record Intercept(UUID guard, UUID threat, Position at) implements GuardOrder {
    }

    /** Join the squad at {@code point} before attacking. */
    record Muster(UUID guard, Position point) implements GuardOrder {
    }

    /** Cover a villager's way to safety: stand {@code at} its path, between it and the threat. */
    record Escort(UUID guard, UUID civilian, Position at) implements GuardOrder {
    }

    /** Stay at the rally point, with the villagers gathered there. */
    record HoldRally(UUID guard, Position rally) implements GuardOrder {
    }

    /** Hold a post on an archer tower or on the walk of the wall: stand on it and shoot from up there (RP.1). */
    record Post(UUID guard, Position at) implements GuardOrder {
    }

    /** Night round: walk to the next {@code waypoint} of the village's route. */
    record Round(UUID guard, Position waypoint) implements GuardOrder {
    }

    /** Off duty for the night: stay put at {@code at}, a refuge, instead of wandering off. */
    record Rest(UUID guard, Position at) implements GuardOrder {
    }

    /** Nothing to do: the guard goes about its vanilla life. */
    record Patrol(UUID guard) implements GuardOrder {
    }
}
