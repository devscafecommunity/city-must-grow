package com.devscafe.citymustgrow.core.bow;

import java.util.List;
import java.util.Objects;

/**
 * What a troop's equipment asks for instead of an item, where a bow of the fletcher's woods would
 * go (decision {@code arco-e-flecheiro}, section 7): a bow of {@code wood} alone, resolved to a
 * real bow item when the soldier is actually equipped (its loader's {@code BowItems} is bound by
 * then), never at the persona file's own parsing.
 */
public record BowArming(String wood) {

    public BowArming {
        Objects.requireNonNull(wood, "wood");
    }

    /** Why {@code bowyer} cannot arm anyone with this; empty when the wood is one of its own. */
    public List<String> problems(Bowyer bowyer) {
        return bowyer.wood(wood).isPresent() ? List.of() : List.of("no bow wood " + wood);
    }
}
