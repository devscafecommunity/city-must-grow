package com.devscafe.citymustgrow.core.village;

import java.util.List;

/**
 * How the village is doing day to day: consecutive days short of food, consecutive days empty,
 * and its {@link Chronicle log}.
 */
public final class Life {

    /** Days short of food in a row after which the village is rationing. */
    public static final int RATIONING_AFTER_DAYS = 3;

    /** The saved form. */
    public record State(int hungerDays, int emptyDays, List<Chronicle.Entry> chronicle) {

        public static final State NEW = new State(0, 0, List.of());

        public State {
            chronicle = List.copyOf(chronicle);
        }
    }

    private final Chronicle chronicle = new Chronicle();
    private int hungerDays;
    private int emptyDays;

    public Chronicle chronicle() {
        return chronicle;
    }

    public int hungerDays() {
        return hungerDays;
    }

    public int emptyDays() {
        return emptyDays;
    }

    public boolean rationing() {
        return hungerDays >= RATIONING_AFTER_DAYS;
    }

    /** One more day short of food; true on the day rationing begins. */
    public boolean hungryDay() {
        hungerDays++;
        return hungerDays == RATIONING_AFTER_DAYS;
    }

    /** A day with enough food; true if the village was rationing and is not any more. */
    public boolean fedDay() {
        boolean wasRationing = rationing();
        hungerDays = 0;
        return wasRationing;
    }

    public void dayWithPeople() {
        emptyDays = 0;
    }

    public void emptyDay() {
        emptyDays = emptyDays == Integer.MAX_VALUE ? emptyDays : emptyDays + 1;
    }

    State state() {
        return new State(hungerDays, emptyDays, chronicle.entries());
    }

    void restore(State saved) {
        hungerDays = saved.hungerDays();
        emptyDays = saved.emptyDays();
        chronicle.restore(saved.chronicle());
    }
}
