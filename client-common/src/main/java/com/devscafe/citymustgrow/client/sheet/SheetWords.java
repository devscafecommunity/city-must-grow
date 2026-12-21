package com.devscafe.citymustgrow.client.sheet;

import com.devscafe.citymustgrow.protocol.PlayerSheetView;
import java.util.Locale;

/** How the character sheet's numbers read (decision ficha-do-jogador): pure, so tested without a game. */
public final class SheetWords {

    private static final int BASIS_PER_PERCENT = 100;

    private SheetWords() {
    }

    /** A bonus's amount as shown: {@code 10%}, {@code 4}, or basis points as a percentage ({@code 1.5%}). */
    public static String amount(PlayerSheetView.Unit unit, int value) {
        return switch (unit) {
            case PERCENT -> value + "%";
            case POINTS -> Integer.toString(value);
            case BASIS_POINTS -> percent(value) + "%";
        };
    }

    private static String percent(int basisPoints) {
        if (basisPoints % BASIS_PER_PERCENT == 0) {
            return Integer.toString(basisPoints / BASIS_PER_PERCENT);
        }
        return String.format(Locale.ROOT, "%.2f", basisPoints / (double) BASIS_PER_PERCENT).replaceAll("0+$", "");
    }

    /** The share of a level done, for a gauge: full at the top (no next level). */
    public static double fraction(PlayerSheetView.SkillLine skill) {
        return skill.span() == 0 ? 1.0 : Math.clamp((double) skill.into() / skill.span(), 0.0, 1.0);
    }
}
