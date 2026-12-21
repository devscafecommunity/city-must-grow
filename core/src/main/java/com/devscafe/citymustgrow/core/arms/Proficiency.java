package com.devscafe.citymustgrow.core.arms;

import java.util.Locale;

/** A kind of weapon a player gets better with by using it (decision armas-e-maos §4), in the tab's order. */
public enum Proficiency {
    ONE_HANDED, TWO_HANDED, POLEARM, SHIELD, BOW, CROSSBOW, THROWING;

    /** Its name in lang keys, tags and saves. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
