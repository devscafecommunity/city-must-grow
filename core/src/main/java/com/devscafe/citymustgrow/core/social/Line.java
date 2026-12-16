package com.devscafe.citymustgrow.core.social;

import java.util.List;
import java.util.Objects;

/**
 * Something a person says: a key a front end translates ({@code citymustgrow.talk.news.0}) and
 * what goes into it. Ids, never sentences: the player's language words it.
 *
 * @param key      what is said
 * @param fallback said instead where the front end has no words for {@code key}; empty for none
 * @param args     what goes into it, in order
 */
public record Line(String key, String fallback, List<Part> args) {

    /** What a part of a line is, for the front end to word it. */
    public enum Kind {
        /** Plain text: a name. */
        TEXT,
        /** A number. */
        NUMBER,
        /** An entry of the village's chronicle: its key, and {@code amount}. */
        CHRONICLE,
        /** A profession or office id, worded as a job. */
        JOB,
        /** An item id. */
        ITEM,
        /** A building type id. */
        BUILDING
    }

    /** One argument of a line. */
    public record Part(Kind kind, String value, long amount) {

        public Part {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(value, "value");
        }

        public static Part text(String text) {
            return new Part(Kind.TEXT, text, 0);
        }

        public static Part number(long number) {
            return new Part(Kind.NUMBER, "", number);
        }

        public static Part of(Kind kind, String value) {
            return new Part(kind, value, 0);
        }
    }

    public Line {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(fallback, "fallback");
        args = List.copyOf(args);
    }

    public static Line of(String key, Part... args) {
        return new Line(key, "", List.of(args));
    }
}
