package com.devscafe.citymustgrow.core.progression;

import java.util.Locale;

/** What a player gets better at by doing it (decision ficha-do-jogador §2), in the sheet's order. */
public enum Skill {
    COMBAT, ARCHERY, RIDING, LEADERSHIP, TRADE, ENGINEERING, SPEECH;

    /** Its name in lang keys and saves. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
