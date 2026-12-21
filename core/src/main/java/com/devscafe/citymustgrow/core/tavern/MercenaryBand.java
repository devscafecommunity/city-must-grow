package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * A band of mercenaries sitting in a tavern this week (decision tavernas-e-mercenarios §4): so many
 * soldiers of one troop of a culture's tree, hired together.
 *
 * @param index its place in the tavern's list this week (what a hire names)
 * @param troop the troop's persona id ({@code citymustgrow:troop/desert/spearman})
 * @param tier  the troop's tier
 * @param count how many soldiers
 */
public record MercenaryBand(int index, ResourceId troop, int tier, int count) {

    public MercenaryBand {
        Objects.requireNonNull(troop, "troop");
        if (index < 0 || tier < 1 || count < 1) {
            throw new IllegalArgumentException("not a band: " + index + " " + troop + " tier " + tier + " x" + count);
        }
    }

    /** What hiring the whole band costs on these terms. */
    public int price(Terms terms) {
        return terms.price(Terms.basePrice(tier) * count);
    }

    /** What one soldier of the band is paid each day on these terms. */
    public int wage(Terms terms) {
        return terms.wage(Terms.baseWage(tier));
    }
}
