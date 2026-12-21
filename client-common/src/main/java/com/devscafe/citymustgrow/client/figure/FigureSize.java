package com.devscafe.citymustgrow.client.figure;

/**
 * How much room someone shown whole takes on a stage (decision ui-kit §figuras), in blocks, and
 * how they rest turned: a person a little turned, as a portrait sits; a rider turned further, so the
 * horse shows its flank instead of its nose. Pure arithmetic, tested without the game.
 *
 * @param height feet (or hooves) to the top of the head
 * @param width  the most they take sideways however they are turned
 * @param rest   degrees they rest turned by
 */
public record FigureSize(float height, float width, float rest) {

    /** Room over the head for a raised helmet's crest or a spear's point. */
    static final float HEADROOM = 0.15f;
    /** A person with arms out and a sword in hand, turned any way. */
    static final float PERSON_WIDTH = 1.3f;
    /** A beast is longer than its hitbox is wide: head and tail stick out. */
    static final float LENGTH_PER_WIDTH = 1.7f;
    /** Turned to show the weapon hand: a shield on the other arm would hide the face. */
    static final float PERSON_REST = 20;
    static final float RIDER_REST = 50;

    /** Someone standing, {@code height} blocks tall. */
    public static FigureSize standing(float height) {
        return new FigureSize(height + HEADROOM, PERSON_WIDTH, PERSON_REST);
    }

    /**
     * Someone {@code riderHeight} tall sitting {@code seat} blocks above the hooves of a beast
     * {@code mountHeight} tall and {@code mountWidth} wide.
     */
    public static FigureSize riding(float seat, float riderHeight, float mountHeight, float mountWidth) {
        float height = Math.max(seat + riderHeight, mountHeight) + HEADROOM;
        return new FigureSize(height, Math.max(PERSON_WIDTH, mountWidth * LENGTH_PER_WIDTH), RIDER_REST);
    }
}
