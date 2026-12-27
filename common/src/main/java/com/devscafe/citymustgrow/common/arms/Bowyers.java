package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.core.bow.Bowyer;

/**
 * The fletcher's one stock of woods and strings (decision arco-e-flecheiro, section 8): {@link
 * Bowyer#DEFAULT} for now, hardcoded like phase 1's woods were; a data pack is phase 2.5's, the
 * same step {@code common.weapon.Armouries} already took for weapons.
 */
public final class Bowyers {

    private static volatile Bowyer current = Bowyer.DEFAULT;

    private Bowyers() {
    }

    public static Bowyer current() {
        return current;
    }

    /** For tests: a bowyer of its own instead of the shipped one. */
    public static void use(Bowyer bowyer) {
        current = bowyer;
    }
}
