package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.function.Supplier;

/**
 * Settlers come to a young village ({@link Boom}): each day, each place it still has open may fill
 * with a grown newcomer. They come only where they would be fed, as a child is born only where it
 * would be: the stock must keep the grown village for the reserve days, and none come while it is
 * rationing ({@link PopulationGrowth#outlook}). An empty village draws nobody, it is abandoned, not
 * settled, unless it is still in its truce ({@link Boom#inTruce}): one that lost everyone in its
 * first days is settled again. The chronicle says how many came. The rules are read each day ({@code boom}), so a
 * config reload applies at once.
 */
public record Settlers(PopulationGrowth births, Supplier<Boom> boom) implements SimulationSystem {

    public static final String SETTLERS_ARRIVED = "settlers_arrived";

    @Override
    public void simulateDay(Village village, DayContext context) {
        var outlook = births.outlook(village);
        boolean empty = outlook.people() == 0;
        if (outlook.rationing() || empty && !boom.get().inTruce(village.life().fortune().founded(), context.day())) {
            return;
        }
        int fed = (int) Math.max(0, Math.min(Integer.MAX_VALUE, outlook.fedPeople() - outlook.people()));
        int open = Math.min(fed, boom.get().openPlaces(village.level(), village.homes(), village.population()));
        int arrived = Quantities.successes(open, boom.get().arrivalChance(), context.random());
        if (arrived > 0) {
            village.growPopulation(arrived);
            village.life().chronicle().record(context.day(), SETTLERS_ARRIVED, arrived);
        }
    }
}
