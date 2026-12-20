package com.devscafe.citymustgrow.core.formation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What one class of troops is doing under the orders given so far.
 *
 * @param movement   where they go
 * @param shape      the shape they form
 * @param fireAtWill whether their shooters loose at foes on their own (else they hold fire)
 * @param mounted    whether their riders stay in the saddle (else they get off and stand on foot)
 * @param held       the ground they hold, while (and only while) holding
 */
public record Stance(Movement movement, Shape shape, boolean fireAtWill, boolean mounted, Optional<Ground> held) {

    /** Before any order: following, in line, shooting at will, in the saddle. */
    public static final Stance DEFAULT = new Stance(Movement.FOLLOW, Shape.LINE, true, true, Optional.empty());

    public Stance {
        Objects.requireNonNull(movement, "movement");
        Objects.requireNonNull(shape, "shape");
        Objects.requireNonNull(held, "held");
        if ((movement == Movement.HOLD) != held.isPresent()) {
            throw new IllegalArgumentException("ground is held while, and only while, holding: " + movement + " " + held);
        }
    }

    Stance moving(Movement movement) {
        return new Stance(movement, shape, fireAtWill, mounted, Optional.empty());
    }

    Stance holding(Ground ground) {
        return new Stance(Movement.HOLD, shape, fireAtWill, mounted, Optional.of(ground));
    }

    Stance forming(Shape shape) {
        return new Stance(movement, shape, fireAtWill, mounted, held);
    }

    Stance firing(boolean fireAtWill) {
        return new Stance(movement, shape, fireAtWill, mounted, held);
    }

    Stance riding(boolean mounted) {
        return new Stance(movement, shape, fireAtWill, mounted, held);
    }

    /** The orders in force, one of each {@link Order.Category}: what the HUD tells. */
    public List<Order> standing() {
        return List.of(Order.valueOf(movement.name()), Order.valueOf(shape.name()), fireAtWill ? Order.FIRE_AT_WILL : Order.HOLD_FIRE,
                mounted ? Order.MOUNT : Order.DISMOUNT);
    }
}
