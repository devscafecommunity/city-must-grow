package com.devscafe.citymustgrow.core.governance;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * What moves a royal village's contentment each day, each read from a table (decision
 * direito-de-reinar §5). The day's change is the sum of the factors ({@link #all}).
 */
public enum Factor {
    /** Full granaries cheer, empty ones and hunger anger; rationing softens hunger. */
    FOOD,
    /** Peace cheers; the dead, damage and a village with nobody to guard it frighten. */
    SAFETY,
    /** The tax in force ({@link Tax#mood}). */
    TAXES,
    /** Unpaid soldiers spread their grumbling. */
    WAGES,
    /** The decree in force ({@link Decree#mood}). */
    DECREE;

    /** A row of a table: when {@code when} holds, {@code mood}. */
    record Row(Predicate<Day> when, int mood) {
    }

    /** What a factor reads: the day's facts, the tax and decree in force, whether the soldiers were paid. */
    record Day(Facts facts, Tax tax, Optional<Decree> decree, boolean paid) {
    }

    /** Food: the first row that holds. */
    static final List<Row> FOOD_ROWS = List.of(
            new Row(day -> day.facts().hungerDays() > 0, -6),
            new Row(day -> day.facts().foodDays() < 1, -4),
            new Row(day -> day.facts().foodDays() < 3, -2),
            new Row(day -> day.facts().foodDays() < 7, 1),
            new Row(day -> true, 2));
    /** The worst rationing lets hunger do. */
    static final int RATIONED_FLOOR = -2;
    /** Safety: every row that holds. */
    static final List<Row> SAFETY_ROWS = List.of(
            new Row(day -> day.facts().villagersKilled() > 0, -3),
            new Row(day -> day.facts().buildingsDamaged() > 0, -1),
            new Row(day -> day.facts().villagersKilled() == 0 && day.facts().buildingsDamaged() == 0, 1),
            new Row(day -> day.facts().soldiers() == 0, -2));
    /** Soldiers who were not paid today. */
    static final int UNPAID = -3;

    /** What each factor does to contentment today. */
    public static Map<Factor, Integer> all(Facts facts, Tax tax, Optional<Decree> decree, boolean paid) {
        var day = new Day(facts, tax, decree, paid);
        var moods = new EnumMap<Factor, Integer>(Factor.class);
        moods.put(FOOD, food(day));
        moods.put(SAFETY, SAFETY_ROWS.stream().filter(row -> row.when().test(day)).mapToInt(Row::mood).sum());
        moods.put(TAXES, tax.mood());
        moods.put(WAGES, paid ? 0 : UNPAID);
        moods.put(DECREE, decree.map(Decree::mood).orElse(0));
        return moods;
    }

    private static int food(Day day) {
        int mood = FOOD_ROWS.stream().filter(row -> row.when().test(day)).findFirst().map(Row::mood).orElse(0);
        return day.decree().filter(Decree.RATIONING::equals).isPresent() ? Math.max(RATIONED_FLOOR, mood) : mood;
    }

    /** The day's change: the sum of the factors. */
    public static int sum(Map<Factor, Integer> moods) {
        return moods.values().stream().mapToInt(Integer::intValue).sum();
    }
}
