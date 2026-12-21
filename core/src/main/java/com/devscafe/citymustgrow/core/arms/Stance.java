package com.devscafe.citymustgrow.core.arms;

import java.util.List;

/**
 * What the two hands make together (decision armas-e-maos §3).
 *
 * @param drilled       the proficiencies wielded now, whose effects count (main hand first)
 * @param offHandStrike a one-handed weapon in each hand: the off hand strikes after the main
 * @param encumbered    a two-handed weapon with something in the off hand
 * @param shieldBlocks  a shield in the off hand that may block
 */
public record Stance(List<Proficiency> drilled, boolean offHandStrike, boolean encumbered, boolean shieldBlocks) {

    public Stance {
        drilled = List.copyOf(drilled);
    }
}
