package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Objects;

/** Turns {@code inputCount} of one resource into {@code outputCount} of another (vanilla crafting). */
public record Recipe(ResourceId input, int inputCount, ResourceId output, int outputCount) {

    /** Three wheat make one bread, as at a vanilla crafting table. */
    public static final Recipe BREAD = new Recipe(ResourceId.parse("wheat"), 3, ResourceId.parse("bread"), 1);
    /** Three sugar cane make three paper (R1.11, for the cartographer's work, R2.22). */
    public static final Recipe PAPER = new Recipe(ResourceId.parse("sugar_cane"), 3, ResourceId.parse("paper"), 3);

    public Recipe {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(output, "output");
        if (inputCount <= 0 || outputCount <= 0) {
            throw new IllegalArgumentException("counts must be positive: " + inputCount + " -> " + outputCount);
        }
    }

    /** Crafts as many times as the stock allows and has room for; returns the output produced. */
    public long craftAll(Stockpile stock) {
        long times = Math.min(stock.amount(input) / inputCount, stock.room(output) / outputCount);
        if (times == 0) {
            return 0;
        }
        stock.withdrawUpTo(input, times * inputCount);
        stock.deposit(output, times * outputCount);
        return times * outputCount;
    }
}
