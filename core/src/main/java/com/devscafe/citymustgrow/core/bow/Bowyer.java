package com.devscafe.citymustgrow.core.bow;

import java.util.List;
import java.util.Optional;

/**
 * The fletcher's staves, phase 1 (decision arco-e-flecheiro, section 2): three woods, from the
 * quick hunting bow to the war bow. Hardcoded in Java for now, the same way the table's plain iron
 * weapons were before the forge's data pack (decision forja-e-armas, section 12): a data pack of
 * {@code bow_wood}/{@code bow_string} files is phase 2's.
 */
public record Bowyer(List<BowWood> woods) {

    /** The longbow's own numbers (decision armas-e-maos, {@code LongbowItem}) are the war bow's here. */
    public static final Bowyer DEFAULT = new Bowyer(List.of(
            new BowWood("ash", 3.0f, 18, 300),
            new BowWood("elm", 3.3f, 24, 340),
            new BowWood("yew", 3.6f, 30, 384)));

    public Bowyer {
        woods = List.copyOf(woods);
    }

    public Optional<BowWood> wood(String id) {
        return woods.stream().filter(wood -> wood.id().equals(id)).findFirst();
    }
}
