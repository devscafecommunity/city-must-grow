package com.devscafe.citymustgrow.core.formation;

/**
 * An order a player gives a group (decision formacoes §2), after Mount &amp; Blade's: each changes one
 * thing of a class's {@link Stance}, given where the player stands and looks when they give it.
 */
public enum Order {
    /** Follow me. */
    FOLLOW(Category.MOVEMENT, (stance, ground) -> stance.moving(Movement.FOLLOW)),
    /** Hold this position: where the player stands, facing where they look. */
    HOLD(Category.MOVEMENT, (stance, ground) -> stance.holding(ground)),
    /** Charge! */
    CHARGE(Category.MOVEMENT, (stance, ground) -> stance.moving(Movement.CHARGE)),
    /** Advance {@link #STEP} blocks: from the ground held, or from the player when following. */
    ADVANCE(Category.MOVEMENT, (stance, ground) -> stance.holding(from(stance, ground).step(Order.STEP))),
    /** Fall back {@link #STEP} blocks. */
    FALL_BACK(Category.MOVEMENT, (stance, ground) -> stance.holding(from(stance, ground).step(-Order.STEP))),
    LINE(Category.FORMATION, (stance, ground) -> stance.forming(Shape.LINE)),
    SHIELD_WALL(Category.FORMATION, (stance, ground) -> stance.forming(Shape.SHIELD_WALL)),
    LOOSE(Category.FORMATION, (stance, ground) -> stance.forming(Shape.LOOSE)),
    COLUMN(Category.FORMATION, (stance, ground) -> stance.forming(Shape.COLUMN)),
    WEDGE(Category.FORMATION, (stance, ground) -> stance.forming(Shape.WEDGE)),
    CIRCLE(Category.FORMATION, (stance, ground) -> stance.forming(Shape.CIRCLE)),
    FIRE_AT_WILL(Category.FIRE, (stance, ground) -> stance.firing(true)),
    HOLD_FIRE(Category.FIRE, (stance, ground) -> stance.firing(false)),
    MOUNT(Category.RIDING, (stance, ground) -> stance.riding(true)),
    DISMOUNT(Category.RIDING, (stance, ground) -> stance.riding(false));

    /** How far an advance or a fall back moves the ground held, in blocks. */
    public static final double STEP = 8;

    /** The pages of the orders' menu, Mount &amp; Blade's F1..F4. */
    public enum Category { MOVEMENT, FORMATION, FIRE, RIDING }

    @FunctionalInterface
    private interface Effect {
        Stance apply(Stance stance, Ground ground);
    }

    private final Category category;
    private final Effect effect;

    Order(Category category, Effect effect) {
        this.category = category;
        this.effect = effect;
    }

    public Category category() {
        return category;
    }

    /** What {@code stance} becomes under this order, given by a player on {@code ground}. */
    public Stance apply(Stance stance, Ground ground) {
        return effect.apply(stance, ground);
    }

    /** The ground an advance or a fall back is counted from. */
    private static Ground from(Stance stance, Ground ground) {
        return stance.held().orElse(ground);
    }
}
