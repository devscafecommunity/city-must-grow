package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.craft.Chain;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * Abstract crafting (R1.32-R1.34): each chain runs only with living, employed workers of its job
 * (for a workshop's chain, its craftsmen who worked at the village's workshops today)
 * and a best worker of the level it asks for, uses only what the village does not keep back for
 * its own needs, and waits {@code maturityDays} after its inputs are first all in stock, so the
 * raw material is on the market for a few days before it is made into something else.
 */
public record Crafting(Crafts crafts, CraftingContext context) implements SimulationSystem {

    public static final String CRAFTED = "chain_crafted";

    @Override
    public void simulateDay(Village village, DayContext day) {
        for (var chain : crafts.chains()) {
            craft(village, chain, day.day());
        }
    }

    private void craft(Village village, Chain chain, long day) {
        var life = village.life();
        // A workshop's chain is made by the craftsmen who worked there today, an abstract one by the job's workers.
        long workers = chain.workshop().isPresent() ? context.craftsmen(village.id(), chain.job())
                : village.workforce().workers(chain.job());
        long batches = batchesPossible(village, chain);
        if (workers == 0 || context.level(village.id(), chain.job()) < chain.minLevel() || batches == 0) {
            life.clearReady(chain.id());
            return;
        }
        long since = life.readySince(chain.id()).orElseGet(() -> {
            life.markReady(chain.id(), day);
            return day;
        });
        if (day - since < chain.maturityDays()) {
            return;
        }
        long made = Math.min(Math.min(batches, workers * chain.batchesPerWorker()), batchesStorable(village, chain));
        if (made == 0) {
            return;
        }
        chain.inputs().forEach((good, n) -> village.stockpile().withdrawUpTo(good, n * made));
        chain.outputs().forEach((good, n) -> village.stockpile().deposit(good, n * made));
        life.clearReady(chain.id());
        life.chronicle().record(day, CRAFTED, made);
    }

    /** Batches whose outputs the stock has room for: nothing is made to be turned away. */
    private static long batchesStorable(Village village, Chain chain) {
        long batches = Long.MAX_VALUE;
        for (var output : chain.outputs().entrySet()) {
            batches = Math.min(batches, village.stockpile().room(output.getKey()) / Math.max(1, output.getValue()));
        }
        return batches;
    }

    /** Batches the stock allows once what the village keeps back is set aside. */
    private long batchesPossible(Village village, Chain chain) {
        long batches = Long.MAX_VALUE;
        for (var input : chain.inputs().entrySet()) {
            long free = village.stockpile().amount(input.getKey()) - context.reserved(village.id(), input.getKey());
            batches = Math.min(batches, Math.max(0, free) / input.getValue());
        }
        return batches;
    }
}
