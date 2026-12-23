package com.devscafe.citymustgrow.core.apprentice;

import com.devscafe.citymustgrow.core.weapon.Forging;
import java.util.List;
import java.util.OptionalInt;

/**
 * The named values a goal may set a threshold by, as places on a ladder: an authored path says
 * {@code "quality": "balanced"} and an event carries the same place as a number.
 */
public final class Scales {

    /** The number of an event that is a place on {@link Forging#LADDER}. */
    public static final String QUALITY = "quality";
    /** The number of an event that is a place on {@link #METALS}. */
    public static final String METAL = "metal";
    /** The metals from the poorest to the best, by hardness. */
    public static final List<String> METALS = List.of("poor_iron", "bronze", "wrought_iron", "steel", "pattern_welded_steel",
            "tempered_steel");

    private Scales() {
    }

    /** The ladder a number is a place on; empty for a plain count. */
    public static List<String> ladder(String number) {
        return QUALITY.equals(number) ? Forging.LADDER : METAL.equals(number) ? METALS : List.of();
    }

    /** The place of {@code name} on the ladder of {@code number}; empty when it is not on it. */
    public static OptionalInt place(String number, String name) {
        int at = ladder(number).indexOf(name);
        return at < 0 ? OptionalInt.empty() : OptionalInt.of(at);
    }

    /** The name of a place, or the number itself where there is no ladder. */
    public static String name(String number, int place) {
        var ladder = ladder(number);
        return place >= 0 && place < ladder.size() ? ladder.get(place) : Integer.toString(place);
    }
}
