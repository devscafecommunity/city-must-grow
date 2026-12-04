package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Comparator;
import java.util.Objects;

/** An unordered pair of villages: the key of their relation and of the road between them. */
public record Link(VillageId first, VillageId second) implements Comparable<Link> {

    private static final Comparator<Link> ORDER = Comparator.comparing(Link::first).thenComparing(Link::second);

    public Link {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(second, "second");
        if (first.compareTo(second) >= 0) {
            throw new IllegalArgumentException("use Link.between: " + first + " must sort before " + second);
        }
    }

    public static Link between(VillageId one, VillageId other) {
        return one.compareTo(other) < 0 ? new Link(one, other) : new Link(other, one);
    }

    public boolean involves(VillageId village) {
        return first.equals(village) || second.equals(village);
    }

    public VillageId other(VillageId village) {
        return first.equals(village) ? second : first;
    }

    @Override
    public int compareTo(Link other) {
        return ORDER.compare(this, other);
    }
}
