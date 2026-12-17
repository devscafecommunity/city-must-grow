package com.devscafe.citymustgrow.ui.layout;

/**
 * How big a box is along one side: a fixed size, the size of its content ({@link #FIT}), or a share
 * of the room its parent has left once the others took theirs ({@link #fill}, by weight).
 */
public sealed interface Sizing {

    Sizing FIT = new Fit();

    static Sizing fixed(int pixels) {
        return new Fixed(pixels);
    }

    static Sizing fill() {
        return new Fill(1);
    }

    static Sizing fill(int weight) {
        return new Fill(weight);
    }

    record Fixed(int pixels) implements Sizing {
        public Fixed {
            pixels = Math.max(0, pixels);
        }
    }

    record Fit() implements Sizing {
    }

    record Fill(int weight) implements Sizing {
        public Fill {
            if (weight < 1) {
                throw new IllegalArgumentException("a share has a weight of 1 at least: " + weight);
            }
        }
    }
}
