package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.UUID;

/** An intention for one villager in danger or under alarm. */
public sealed interface CivilianOrder {

    UUID civilian();

    /** Go to the rally point, where the guards are. */
    record Shelter(UUID civilian, Position rally) implements CivilianOrder {
    }

    /** Run away from {@code danger}: the rally point itself is not safe. */
    record FleeFrom(UUID civilian, Position danger) implements CivilianOrder {
    }
}
