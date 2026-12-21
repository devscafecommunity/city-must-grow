package com.devscafe.citymustgrow.core.reading;

import java.util.Locale;

/** How rare a book is: what a seller asks for it and how it shines; the numbers are each book's own. */
public enum Rarity {
    COMMON, UNCOMMON, RARE;

    /** Its name in data packs and lang keys. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
