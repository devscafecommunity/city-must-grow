package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.rules.RuleBook;
import java.util.List;

/**
 * The standard daily pipeline, in order: decide (rules), settlers arrive, allocate work, produce,
 * eat, leave in hard times, be born, keep the treasury, count the days empty.
 */
public final class StandardSystems {

    public static final int RESERVE_DAYS = 3;
    /** The chance each free home has of filling in a day ({@link PopulationGrowth}). */
    public static final double BIRTH_CHANCE = 0.5;

    private StandardSystems() {
    }

    public static List<SimulationSystem> of(Economy economy, RuleBook rules) {
        return of(economy, rules, Crafts.NONE, new CraftingContext());
    }

    /** With the production chains, which craft right after the day's work and before anybody eats. */
    public static List<SimulationSystem> of(Economy economy, RuleBook rules, Crafts crafts, CraftingContext context) {
        return of(economy, rules, crafts, context, Tuning.DEFAULT);
    }

    /** As the server tunes it ({@code tuning}: the config, read each day). */
    public static List<SimulationSystem> of(Economy economy, RuleBook rules, Crafts crafts, CraftingContext context,
                                            Tuning tuning) {
        var births = new PopulationGrowth(economy.diet(), RESERVE_DAYS, BIRTH_CHANCE);
        return List.of(
                new RuleSystem(rules, economy.diet()),
                // Settlers come at dawn, so they are put to work the day they arrive.
                new Settlers(births, tuning.boom()),
                new WorkforceAllocation(economy),
                new JobProduction(economy),
                new Crafting(crafts, context),
                new Feeding(economy.diet()),
                new Emigration(economy.diet(), tuning.decline()),
                births,
                new Treasury(),
                new Emptiness());
    }
}
