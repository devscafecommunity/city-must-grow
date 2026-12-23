package com.devscafe.citymustgrow.common.guide;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The guide books the mod ships (decision livros-guia), as the server knows them: an id and the
 * colour of the cover. Everything else of a book is the client's. No game class is touched here,
 * so tests read it without the game.
 */
public final class Guides {

    /** The forge's manual. */
    public static final String MAN_AT_FORGE = "man_at_forge";
    /** Each shipped book with its cover's colour, 0xRRGGBB (the same its book file says; a test holds them together). */
    public static final Map<String, Integer> SHIPPED = shipped();

    private Guides() {
    }

    private static Map<String, Integer> shipped() {
        var books = new LinkedHashMap<String, Integer>();
        books.put(MAN_AT_FORGE, 0x7A2E1E);
        return java.util.Collections.unmodifiableMap(books);
    }
}
