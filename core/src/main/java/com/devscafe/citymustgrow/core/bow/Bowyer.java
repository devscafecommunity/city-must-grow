package com.devscafe.citymustgrow.core.bow;

import java.util.List;
import java.util.Optional;

/**
 * The fletcher's staves and strings, phase 1 and 2 (decision arco-e-flecheiro, sections 2 and 8):
 * three woods, from the quick hunting bow to the war bow, and three strings, from plain plant fibre
 * to silk. Hardcoded in Java for now, the same way the table's plain iron weapons were before the
 * forge's data pack (decision forja-e-armas, section 12): a data pack of {@code bow_wood}/
 * {@code bow_string} files is phase 2.5's.
 */
public record Bowyer(List<BowWood> woods, List<BowString> strings) {

    /** The longbow's own numbers (decision armas-e-maos, {@code LongbowItem}) are the war bow's here. */
    public static final Bowyer DEFAULT = new Bowyer(List.of(
            new BowWood("ash", 3.0f, 18, 300),
            new BowWood("elm", 3.3f, 24, 340),
            new BowWood("yew", 3.6f, 30, 384)),
            List.of(
                    new BowString("plant_fiber", 1.0, 1.0),
                    new BowString("sinew", 1.05, 1.3),
                    new BowString("silk", 1.1, 0.85)));

    public Bowyer {
        woods = List.copyOf(woods);
        strings = List.copyOf(strings);
    }

    public Optional<BowWood> wood(String id) {
        return woods.stream().filter(wood -> wood.id().equals(id)).findFirst();
    }

    public Optional<BowString> string(String id) {
        return strings.stream().filter(string -> string.id().equals(id)).findFirst();
    }
}
