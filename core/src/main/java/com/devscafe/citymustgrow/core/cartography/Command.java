package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;

/** One thing the governor does with the Cartographer's Hand; {@link OrderDesk#rule} says whether it stands. */
public sealed interface Command {

    /** Keeps a stretch of land for a kind ({@link Zone}). */
    record MarkZone(Zone zone) implements Command {
    }

    /** Gives back the zone over the column. */
    record ClearZone(int x, int z) implements Command {
    }

    /** Pins a building to come next, near {@code spot} if one is given. */
    record PinBuilding(ResourceId building, Optional<Position> spot) implements Command {
    }

    /** Takes the pin off. */
    record Unpin() implements Command {
    }

    /** Moves a need {@code by} places in the order the village weighs its needs (below zero: up). */
    record Prioritise(ResourceId need, int by) implements Command {
    }

    /** The village weighs its needs itself again. */
    record ResetPriorities() implements Command {
    }

    /** Orders the building on the lot at {@code origin} taken down, or takes the order back. */
    record Demolish(Position origin) implements Command {
    }

    /** Pins the improvement of the building on the lot at {@code origin}. */
    record Upgrade(Position origin) implements Command {
    }

    /** Draws a road from one point to another. */
    record DrawRoad(Position from, Position to) implements Command {
    }

    /** Takes back the road at {@code index} of the orders. */
    record CancelRoad(int index) implements Command {
    }
}
