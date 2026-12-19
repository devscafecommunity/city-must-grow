package com.devscafe.citymustgrow.ui.layout;

/**
 * Which way a 3D figure faces (decision ui-kit §figuras): left alone it sways gently either side of
 * where it rests, as if breathing; once the player drags it round it faces where they left it.
 * Degrees about the figure's own upright axis, 0 facing the player. Pure: time comes in.
 */
public final class Turn {

    /** How far either side it sways, degrees. */
    public static final float SWAY = 18;
    /** How long one sway there and back takes. */
    public static final long PERIOD_MS = 9_000;
    /** How far a pixel of drag turns it. */
    public static final float DEGREES_PER_PIXEL = 2.5f;

    private final float rest;
    private final long since;
    private float turned;
    private boolean dragged;

    /** Resting at {@code rest} degrees, swaying from {@code since} (milliseconds). */
    public Turn(float rest, long since) {
        this.rest = rest;
        this.since = since;
    }

    /** Which way it faces at {@code now}, in (−180, 180]. */
    public float yaw(long now) {
        float sway = dragged ? 0 : (float) (SWAY * Math.sin(2 * Math.PI * (now - since) / PERIOD_MS));
        return wrap(rest + turned + sway);
    }

    /** The pointer dragged it {@code dx} pixels sideways: it turns with it, and stops swaying. */
    public void drag(double dx) {
        turned = wrap(turned + (float) dx * DEGREES_PER_PIXEL);
        dragged = true;
    }

    /** Whether the player turned it. */
    public boolean dragged() {
        return dragged;
    }

    private static float wrap(float degrees) {
        float wrapped = degrees % 360;
        if (wrapped > 180) {
            return wrapped - 360;
        }
        return wrapped <= -180 ? wrapped + 360 : wrapped;
    }
}
