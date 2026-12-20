package com.devscafe.citymustgrow.core.arms;

import java.util.ArrayList;
import java.util.Optional;

/**
 * The rules of the two hands (decision armas-e-maos §3): a one-handed weapon in each hand strikes
 * with the off hand too; a two-handed weapon wants the off hand empty, or it is encumbered and its
 * shield does not block; a shield in the off hand blocks and is drilled.
 */
public final class Hands {

    private Hands() {
    }

    public static Stance stance(Hold main, Hold off) {
        boolean encumbered = main.grip() == Grip.TWO_HANDS && off.grip() != Grip.EMPTY;
        boolean strike = main.grip() == Grip.ONE_HAND && off.grip() == Grip.ONE_HAND;
        boolean blocks = off.grip() == Grip.SHIELD && !encumbered;
        var drilled = new ArrayList<Proficiency>();
        main.proficiency().ifPresent(drilled::add);
        Optional<Proficiency> second = blocks ? off.proficiency() : Optional.empty();
        second.filter(each -> !drilled.contains(each)).ifPresent(drilled::add);
        return new Stance(drilled, strike, encumbered, blocks);
    }
}
