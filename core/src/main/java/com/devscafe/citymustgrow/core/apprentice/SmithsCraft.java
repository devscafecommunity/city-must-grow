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
    /** What the armoury pays for a common iron weapon: a head on a shaft, and one of blade, guard, grip and pommel. */
    public static final int POLE_WORTH = 2;
    public static final int WHOLE_WORTH = 3;
    /** The parts of a whole weapon. */
    public static final int WHOLE_PARTS = 4;
    /** How many times more steel (or better) is worth. */
    public static final int STEEL_WORTH = 2;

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
     * What a village pays a journeyman or a master for a weapon of their making, in emeralds: more
     * for a weapon of four parts than for a head on a shaft, twice for steel or better, and once
     * more for each step of make from common up. Nothing for work below common: it is not bought.
     */
    public static int worth(Family family, String material, String quality) {
        int make = Forging.LADDER.indexOf(quality) - Forging.LADDER.indexOf("common") + 1;
        if (make <= 0) {
            return 0;
        }
        int parts = family.slots().size() >= WHOLE_PARTS ? WHOLE_WORTH : POLE_WORTH;
        int metal = Scales.METALS.indexOf(material) >= Scales.METALS.indexOf("steel") ? STEEL_WORTH : 1;
        return parts * metal * make;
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
