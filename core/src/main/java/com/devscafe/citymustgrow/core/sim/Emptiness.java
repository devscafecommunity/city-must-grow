package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.village.Village;

/** Counts consecutive days a village has had nobody in it: its lifecycle (R0.3) follows from that. */
public record Emptiness() implements SimulationSystem {

    public static final String EMPTIED = "emptied";

    @Override
    public void simulateDay(Village village, DayContext context) {
        if (village.population() > 0) {
            village.life().dayWithPeople();
            return;
        }
        if (village.life().emptyDays() == 0) {
            village.life().chronicle().record(context.day(), EMPTIED, 0);
        }
        village.life().emptyDay();
    }
}
