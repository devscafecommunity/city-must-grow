package com.devscafe.citymustgrow.core.craft;

import java.util.Comparator;
import java.util.List;

/** The production chains data packs define, in id order. */
public record Crafts(List<Chain> chains) {

    public static final Crafts NONE = new Crafts(List.of());

    public Crafts {
        chains = chains.stream().sorted(Comparator.comparing(Chain::id)).toList();
    }
}
