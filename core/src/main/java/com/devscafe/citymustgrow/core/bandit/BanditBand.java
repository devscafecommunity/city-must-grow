package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.ArrayList;
import java.util.List;

/**
 * Who a band is made of (decision bandidos-e-desvantagem §3.3): each one the landscape's troop half
 * the time, a looter otherwise. Bigger against bigger parties, never more than {@link #MOST}.
 */
public final class BanditBand {

    /** A band is never bigger than this. */
    public static final int MOST = 8;
    /** At least this many, and up to two more. */
    static final int FEWEST = 2;

    private BanditBand() {
    }

    /** A band met on the road by a party of {@code party} people (the player counted). */
    public static List<BanditKind> compose(Landscape landscape, int party, SimRandom random) {
        int count = Math.min(MOST, FEWEST + random.nextInt(3) + Math.max(0, party) / 2);
        return members(landscape, count, random);
    }

    /** Those who keep a hideout: its chief and two more. */
    public static List<BanditKind> garrison(Landscape landscape, SimRandom random) {
        var garrison = new ArrayList<BanditKind>();
        garrison.add(BanditKind.CHIEF);
        garrison.addAll(members(landscape, 2, random));
        return List.copyOf(garrison);
    }

    /** A raiding party sent from a hideout at a village: two to four. */
    public static List<BanditKind> raiders(Landscape landscape, SimRandom random) {
        return members(landscape, FEWEST + random.nextInt(3), random);
    }

    private static List<BanditKind> members(Landscape landscape, int count, SimRandom random) {
        var local = BanditKind.local(landscape);
        var members = new ArrayList<BanditKind>();
        for (int i = 0; i < count; i++) {
            boolean ofHere = !local.isEmpty() && random.chance(0.5);
            members.add(ofHere ? local.get(random.nextInt(local.size())) : BanditKind.LOOTER);
        }
        return List.copyOf(members);
    }
}
