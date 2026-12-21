package com.devscafe.citymustgrow.core.chronicle;

import java.util.List;

/** A sentence of a page: the translation key of its words and the facts in it. */
public record Phrase(String key, List<Arg> args) {

    public Phrase {
        args = List.copyOf(args);
    }

    public static Phrase of(String key, Arg... args) {
        return new Phrase(key, List.of(args));
    }
}
