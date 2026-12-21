package com.devscafe.citymustgrow.client.arms;

import com.devscafe.citymustgrow.protocol.ArmsView;
import java.util.Set;

/** How the «Armas» tab's numbers read (decision armas-e-maos §7): pure, so tested without a game. */
public final class ArmsWords {

    /** Effects that are a share, not a change: read without a sign. */
    private static final Set<String> SHARES = Set.of("off_hand_share");

    private ArmsWords() {
    }

    /** A bonus as shown: {@code +5%}, {@code -10%}, {@code +3}, a share as {@code 40%}, nothing as {@code 0%}. */
    public static String amount(ArmsView.Bonus bonus) {
        var sign = SHARES.contains(bonus.effect()) || bonus.value() <= 0 ? "" : "+";
        var unit = bonus.unit() == ArmsView.Unit.PERCENT ? "%" : "";
        return sign + bonus.value() + unit;
    }

    /** Whether a bonus helps (green), hurts (red) or does nothing yet (muted). */
    public static int sign(ArmsView.Bonus bonus) {
        return Integer.signum(bonus.value());
    }
}
