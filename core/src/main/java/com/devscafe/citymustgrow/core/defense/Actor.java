package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Someone the defense cares about (villager, guard or hostile): an entity id and where it stands. */
public record Actor(UUID id, Position position) {

    static List<Actor> byId(List<Actor> actors) {
        return actors.stream().sorted(Comparator.comparing(Actor::id)).toList();
    }

    boolean isWithin(Position other, int radius) {
        return position.distanceSquared(other) <= (long) radius * radius;
    }
}
