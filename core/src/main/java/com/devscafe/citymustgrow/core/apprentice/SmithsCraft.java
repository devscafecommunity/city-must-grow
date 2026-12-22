package com.devscafe.citymustgrow.core.apprentice;

import com.devscafe.citymustgrow.core.weapon.Family;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Material;
import com.devscafe.citymustgrow.core.weapon.Slot;
import java.util.EnumMap;

/**
 * What a rank in the smith's craft is worth at the forge (decision aprendizes): how well the
 * fittings a smith does not forge (grip, shaft) come out at the bench, and the best weapon the
 * rules then allow, which is what a path's thresholds are checked against.
 */
public final class SmithsCraft {

    /** The craft's id. */
    public static final String ID = "smith";
    /** What a smith's price is to a colleague of each rank, in hundredths. */
    public static final int JOURNEYMANS_PRICE = 90;
    public static final int MASTERS_PRICE = 75;

    private SmithsCraft() {
    }

    /**
     * How well the fittings turn out at the bench of someone of {@code rank}: someone who is no
     * smith, and an apprentice, fit them plainly, as table-made ones always were.
     */
    public static String fittings(Rank rank) {
        return switch (rank) {
            case MASTER -> "tempered";
            case JOURNEYMAN -> "balanced";
            default -> "common";
        };
    }

    /** The better of a fitting as it was made and as {@code rank} fits it. */
    public static String fitted(String made, Rank rank) {
        String ranked = fittings(rank);
        return Forging.LADDER.indexOf(ranked) > Forging.LADDER.indexOf(made) ? ranked : made;
    }

    /** What a smith of {@code rank} pays for a price of {@code price}: never less than one. */
    public static int price(int price, Rank rank) {
        int share = rank == Rank.MASTER ? MASTERS_PRICE : rank == Rank.JOURNEYMAN ? JOURNEYMANS_PRICE : 100;
        return Math.max(1, (price * share + 99) / 100);
    }

    /**
     * The best quality a weapon of {@code family} in {@code metal} comes to at the bench of
     * {@code rank} when every forged part was worked without fault.
     */
    public static String best(Forging rules, Family family, Material metal, Rank rank) {
        var faultless = new Forging.Work(1, 0, Forging.Quench.RIGHT, rules.grindSweetFrom());
        var qualities = new EnumMap<Slot, String>(Slot.class);
        for (var slot : family.slots()) {
            qualities.put(slot, slot == Slot.GRIP ? fittings(rank) : rules.quality(faultless, metal, slot == Slot.HEAD));
        }
        return Forging.assembled(qualities);
    }
}
