package com.devscafe.citymustgrow.core.sim;

import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Prosperity;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.function.Supplier;

/**
 * Hard times make people leave (decision {@code historia-das-vilas.md} §4). A day the village's
 * prosperity is below what its level expects ({@link Decline#hard}) is a hard day; past
 * {@link Decline#graceDays} of them in a row, each villager may leave, with
 * {@link Decline#leaveChance}. A hamlet expects nothing, so a village just founded never empties
 * this way: only hunger ({@link Feeding}) does that.
 *
 * <p>The chronicle tells when hard times begin (once the grace is over), who left, and when they
 * end. The rules are read each day ({@code decline}), so a config reload applies at once.
 */
public record Emigration(Diet diet, Supplier<Decline> decline) implements SimulationSystem {

    public static final String HARD_TIMES_BEGIN = "hard_times_begin";
    public static final String LEFT_HARD_TIMES = "left_hard_times";
    public static final String HARD_TIMES_END = "hard_times_end";

    @Override
    public void simulateDay(Village village, DayContext context) {
        var rules = decline.get();
        var fortune = village.life().fortune();
        var chronicle = village.life().chronicle();
        if (village.population() == 0 || !rules.hard(village.level(), Prosperity.of(village, diet).total())) {
            if (fortune.easyDay() > rules.graceDays()) {
                chronicle.record(context.day(), HARD_TIMES_END, village.population());
            }
            return;
        }
        int hard = fortune.hardDay();
        if (hard <= rules.graceDays()) {
            return;
        }
        if (hard == rules.graceDays() + 1) {
            chronicle.record(context.day(), HARD_TIMES_BEGIN, village.population());
        }
        int leaving = Quantities.successes(village.population(), rules.leaveChance(), context.random());
        if (leaving > 0) {
            village.shrinkPopulation(leaving);
            chronicle.record(context.day(), LEFT_HARD_TIMES, leaving);
        }
    }
}
