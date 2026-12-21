package com.devscafe.citymustgrow.core.chronicle;

import java.util.List;

/**
 * A page of the chronicle: one day ({@code from == to}) or a run of quiet days folded into one,
 * told in the village's {@code tone}.
 */
public record Page(long from, long to, Tone tone, List<Phrase> phrases) {

    public Page {
        phrases = List.copyOf(phrases);
    }

    public boolean folded() {
        return to > from;
    }
}
