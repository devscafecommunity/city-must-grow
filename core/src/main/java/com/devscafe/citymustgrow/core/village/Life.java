package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.OptionalLong;
import java.util.TreeMap;

/**
 * How the village is doing day to day: consecutive days short of food, consecutive days empty,
 * its {@link Chronicle log}, what threatened it lately ({@link Incidents}) and how it has fared
 * ({@link Fortune}).
 */
public final class Life {

    /** Days short of food in a row after which the village is rationing. */
    public static final int RATIONING_AFTER_DAYS = 3;

    /** The saved form. */
    public record State(int hungerDays, int emptyDays, List<Chronicle.Entry> chronicle,
                        NavigableMap<ResourceId, Long> readySince, List<Incidents.Count> incidents, Fortune.State fortune) {

        public static final State NEW = new State(0, 0, List.of());

        /** No chain waiting, nothing seen. */
        public State(int hungerDays, int emptyDays, List<Chronicle.Entry> chronicle) {
            this(hungerDays, emptyDays, chronicle, new TreeMap<>(), List.of());
        }

        /** A village that never rose nor fell. */
        public State(int hungerDays, int emptyDays, List<Chronicle.Entry> chronicle,
                     NavigableMap<ResourceId, Long> readySince, List<Incidents.Count> incidents) {
            this(hungerDays, emptyDays, chronicle, readySince, incidents, Fortune.State.NEW);
        }

        public State {
            chronicle = List.copyOf(chronicle);
            incidents = List.copyOf(incidents);
            readySince = Collections.unmodifiableNavigableMap(new TreeMap<>(readySince));
        }
    }

    private final Chronicle chronicle = new Chronicle();
    private final Incidents incidents = new Incidents();
    private final Fortune fortune = new Fortune();
    private int hungerDays;
    private int emptyDays;
    /** Day each production chain's inputs were first all in stock (R1.32). */
    private final TreeMap<ResourceId, Long> readySince = new TreeMap<>();

    public Chronicle chronicle() {
        return chronicle;
    }

    public Incidents incidents() {
        return incidents;
    }

    public Fortune fortune() {
        return fortune;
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

    /** Day the chain's inputs were first all in stock, if they still are. */
    public OptionalLong readySince(ResourceId chain) {
        var day = readySince.get(chain);
        return day == null ? OptionalLong.empty() : OptionalLong.of(day);
    }

    public void markReady(ResourceId chain, long day) {
        readySince.put(chain, day);
    }

    public void clearReady(ResourceId chain) {
        readySince.remove(chain);
    }

    State state() {
        return new State(hungerDays, emptyDays, chronicle.entries(), readySince, incidents.counts(), fortune.state());
    }

    void restore(State saved) {
        hungerDays = saved.hungerDays();
        emptyDays = saved.emptyDays();
        chronicle.restore(saved.chronicle());
        incidents.restore(saved.incidents());
        fortune.restore(saved.fortune());
        readySince.clear();
        readySince.putAll(saved.readySince());
    }
}
