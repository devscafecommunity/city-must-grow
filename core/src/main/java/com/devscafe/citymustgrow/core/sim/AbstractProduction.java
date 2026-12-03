package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;

/** Abstract (offline) yield: every villager produces {@code perCapita} of a resource per day. */
public record AbstractProduction(ResourceId resource, double perCapita) implements SimulationSystem {

    @Override
    public void simulateDay(Village village, DayContext context) {
        double expected = village.population() * perCapita;
        village.stockpile().deposit(resource, Quantities.stochasticRound(expected, context.random()));
    }
}
