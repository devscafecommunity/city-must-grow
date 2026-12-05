package com.devscafe.citymustgrow.core.app;

import java.util.ArrayList;
import java.util.List;

/**
 * What a settlement needs before it becomes a village (R0.4): at least {@code minHomes} beds around
 * the bell and at least {@code minFreeResidents} villagers that can actually walk about (not
 * penned in a trading hall cell or a farm). The villager minimum only applies where villagers
 * were seen: a bell with beds and nobody around (an abandoned village) still counts. The bell
 * itself is what makes a candidate.
 */
public record DetectionRules(int minHomes, int minFreeResidents) {

    public static final DetectionRules DEFAULT = new DetectionRules(3, 1);

    public DetectionRules {
        if (minHomes < 1 || minFreeResidents < 0) {
            throw new IllegalArgumentException("a village needs at least one home and a non-negative resident count");
        }
    }

    /** Why the settlement is not a village, one reason each; empty if it passes these rules. */
    public List<String> shortfalls(Settlement settlement) {
        var reasons = new ArrayList<String>();
        if (settlement.homes() < minHomes) {
            reasons.add("only " + settlement.homes() + " beds around the bell, " + minHomes + " needed");
        }
        if (settlement.residents() > 0 && settlement.freeResidents() < minFreeResidents) {
            reasons.add(settlement.freeResidents() + " villagers can move freely (" + settlement.residents()
                    + " around the bell), " + minFreeResidents + " needed: a trading hall or a farm of penned villagers is not a village");
        }
        return reasons;
    }
}
