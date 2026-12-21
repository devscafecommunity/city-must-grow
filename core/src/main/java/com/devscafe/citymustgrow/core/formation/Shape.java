package com.devscafe.citymustgrow.core.formation;

import java.util.ArrayList;
import java.util.List;

/**
 * The shape a class of troops forms (decision formacoes §3): ranks of so many abreast, so far apart;
 * a wedge with its point ahead; a ring facing outwards. Each lays out {@code count} men in its own
 * frame ({@link Slot}): the front's middle at the origin, the ranks behind, a short last rank centred.
 */
public enum Shape {
    /** Ten abreast, a step and a half apart: the default. */
    LINE(Layout.ranks(10, 1.5, 1.5)),
    /** Eight abreast, shoulder to shoulder, shields to the front. */
    SHIELD_WALL(Layout.ranks(8, 1.0, 1.0)),
    /** Eight abreast, three blocks apart: arrows find fewer of them. */
    LOOSE(Layout.ranks(8, 3.0, 3.0)),
    /** Two abreast: for roads and gates. */
    COLUMN(Layout.ranks(2, 1.5, 1.5)),
    /** One at the point, two more in each rank behind. */
    WEDGE(Layout::wedge),
    /** A ring facing outwards, its front man at the anchor. */
    CIRCLE(Layout::circle);

    /** The distance between two men in a wedge or along a ring. */
    static final double SPACING = 1.5;

    private final Layout layout;

    Shape(Layout layout) {
        this.layout = layout;
    }

    /** The places of {@code count} men, in the order they take them. */
    public List<Slot> slots(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("a negative count: " + count);
        }
        return List.copyOf(layout.slots(count));
    }

    /** How a shape lays out its men. */
    @FunctionalInterface
    private interface Layout {

        List<Slot> slots(int count);

        /** Ranks of {@code abreast} men, {@code across} apart within a rank and {@code depth} between ranks. */
        static Layout ranks(int abreast, double across, double depth) {
            return count -> {
                var slots = new ArrayList<Slot>(count);
                for (int first = 0, rank = 0; first < count; first += abreast, rank++) {
                    row(slots, Math.min(abreast, count - first), across, -rank * depth);
                }
                return slots;
            };
        }

        static List<Slot> wedge(int count) {
            var slots = new ArrayList<Slot>(count);
            for (int first = 0, rank = 0; first < count; first += 2 * rank + 1, rank++) {
                row(slots, Math.min(2 * rank + 1, count - first), SPACING, -rank * SPACING);
            }
            return slots;
        }

        static List<Slot> circle(int count) {
            if (count <= 1) {
                return count == 1 ? List.of(new Slot(0, 0, 0)) : List.of();
            }
            double radius = Math.max(SPACING, count * SPACING / (2 * Math.PI));
            var slots = new ArrayList<Slot>(count);
            for (int i = 0; i < count; i++) {
                double turn = 360.0 * i / count;
                double angle = StrictMath.toRadians(turn);
                slots.add(new Slot(clean(radius * StrictMath.sin(angle)), clean(radius * StrictMath.cos(angle) - radius), turn));
            }
            return slots;
        }

        /** {@code men} abreast, centred, {@code forward} ahead of the front. */
        private static void row(List<Slot> slots, int men, double across, double forward) {
            for (int i = 0; i < men; i++) {
                slots.add(new Slot((i - (men - 1) / 2.0) * across, forward, 0));
            }
        }

        /** Rounding dust off a ring's places, so the front man stands at the anchor exactly. */
        private static double clean(double value) {
            double rounded = Math.rint(value * 1e9) / 1e9;
            return rounded == 0 ? 0 : rounded;
        }
    }
}
