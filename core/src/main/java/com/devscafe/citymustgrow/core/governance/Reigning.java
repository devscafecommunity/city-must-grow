package com.devscafe.citymustgrow.core.governance;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Use case: a royal village takes one day of its king's rule (decision direito-de-reinar §5). Its
 * soldiers are paid (from the village's emeralds, then from the king's purse), the tax is taken into
 * the king's purse, its contentment moves by the factors ({@link Factor}) and the ills of a bad reign
 * strike, each by its own rule, in order ({@link #ILLS}): complaints, famine, riot, desertion, revolt.
 * The first {@link GovernanceSettings#graceDays} days are spared: contentment stays calm and nothing
 * strikes. The village's stock, people and chronicle change here; what the world must do (bodies of
 * the dead, a soldier who deserts, a king deposed) comes back as {@link Event}s.
 */
public final class Reigning {

    public static final ResourceId EMERALD = ResourceId.parse("emerald");

    /** Chronicle key: a realm is founded with the Right to Rule (the amount: its settlers). */
    public static final String FOUNDED = "realm_founded";
    /** Chronicle keys of the decrees made (the amount: their days). */
    public static final String DECREED = "realm_decree_";

    /**
     * An ill of a bad reign that struck, with how much, and who died of it: their ids, and the bodies
     * they had in the world (the census forgets a body at death, the world must still lay it down).
     */
    public record Event(Kind kind, long amount, List<InhabitantId> dead, List<UUID> bodies) {

        public Event {
            Objects.requireNonNull(kind, "kind");
            dead = List.copyOf(dead);
            bodies = List.copyOf(bodies);
        }

        /** The chronicle key it is told by. */
        public String key() {
            return "realm_" + kind.name().toLowerCase(Locale.ROOT);
        }
    }

    /** The ills. */
    public enum Kind { COMPLAINTS, FAMINE, RIOT, DESERTION, REVOLT_CRUSHED, REVOLT }

    /** The day taken: the reign after it (empty if the village threw its king out), what struck, what moved it. */
    public record Day(Optional<Reign> reign, List<Event> events, Map<Factor, Integer> factors) {

        public Day {
            events = List.copyOf(events);
            factors = Map.copyOf(factors);
        }

        public boolean deposed() {
            return reign.isEmpty();
        }
    }

    /** The day's working state, which the ills read and change. */
    private static final class Today {
        final Village village;
        final GovernanceSettings settings;
        final SimRandom random;
        final long day;
        final Optional<Decree> decree;
        final Facts facts;
        final Unrest before;
        int contentment;
        Unrest stage;
        int lowDays;
        long lastRiotDay;
        int unpaidDays;
        boolean deposed;
        final List<Event> events = new ArrayList<>();

        Today(Reign reign, Village village, GovernanceSettings settings, SimRandom random, long day, Facts facts) {
            this.village = village;
            this.settings = settings;
            this.random = random;
            this.day = day;
            this.decree = reign.decreeOn(day);
            this.facts = facts;
            this.before = reign.stage();
            this.lowDays = reign.lowDays();
            this.lastRiotDay = reign.lastRiotDay();
        }

        boolean decreed(Decree kind) {
            return decree.filter(kind::equals).isPresent();
        }

        void strike(Kind kind, long amount, List<Inhabitant> dead) {
            dead.forEach(person -> village.census().die(person.id(), day));
            var event = new Event(kind, amount, dead.stream().map(Inhabitant::id).toList(),
                    dead.stream().flatMap(person -> person.body().stream()).toList());
            events.add(event);
            village.life().chronicle().record(day, event.key(), amount);
        }
    }

    /** An ill: strikes or not, by its own rule, on the day's state. */
    @FunctionalInterface
    private interface Ill {
        void strike(Today today);
    }

    /** The ills, in the order they strike. */
    private static final List<Ill> ILLS = List.of(Reigning::complaints, Reigning::famine, Reigning::riot, Reigning::desertion,
            Reigning::revolt);

    /** A revolt put down under martial law needs this many soldiers. */
    static final int CRUSHERS = 2;
    /** The contentment a revolt put down leaves. */
    static final int CRUSHED_TO = 20;
    /** The rebels who fall when a revolt is put down. */
    static final int CRUSHED_DEAD = 1;
    /** Below this, the hungry leave as well as die in a famine. */
    static final int LEAVING_BELOW = Unrest.COMPLAINING.floor();

    private Reigning() {
    }

    /**
     * {@code village} takes {@code day} of {@code reign}. A day already taken changes nothing.
     * {@code random} must be keyed by the world, the village and the day.
     */
    public static Day day(Reign reign, Village village, Diet diet, long day, GovernanceSettings settings, SimRandom random) {
        if (day <= reign.lastDay()) {
            return new Day(Optional.of(reign), List.of(), Map.of());
        }
        var facts = Facts.of(village, diet);
        var stock = village.stockpile();
        long wages = settings.wages(facts.soldiers(), day);
        long fromStock = stock.withdrawUpTo(EMERALD, wages);
        long purse = reign.purse();
        long fromPurse = Math.min(purse, wages - fromStock);
        purse -= fromPurse;
        boolean paid = fromStock + fromPurse >= wages;
        purse += stock.withdrawUpTo(EMERALD, reign.tax().due(facts.population(), day));

        var today = new Today(reign, village, settings, random, day, facts);
        var factors = Factor.all(facts, reign.tax(), today.decree, paid);
        boolean young = reign.young(day, settings);
        int moved = reign.contentment() + Factor.sum(factors);
        today.contentment = Math.max(young ? Unrest.CALM.floor() : 0, Math.min(100, moved));
        today.stage = Unrest.of(today.contentment);
        today.unpaidDays = paid ? 0 : reign.unpaidDays() + 1;
        if (!young) {
            ILLS.forEach(ill -> ill.strike(today));
        }
        if (today.deposed) {
            return new Day(Optional.empty(), today.events, factors);
        }
        return new Day(Optional.of(reign.took(day, today.contentment, today.stage, purse, today.lowDays, today.lastRiotDay,
                today.unpaidDays)), today.events, factors);
    }

    /** What would move the village's contentment if its day were taken now (the governance screen). */
    public static Map<Factor, Integer> outlook(Reign reign, Village village, Diet diet, long day, GovernanceSettings settings) {
        var facts = Facts.of(village, diet);
        long wages = settings.wages(facts.soldiers(), day);
        boolean paid = village.stockpile().amount(EMERALD) + reign.purse() >= wages;
        return Factor.all(facts, reign.tax(), reign.decreeOn(day + 1), paid);
    }

    /** The village grumbles as it falls to complaining or worse. */
    private static void complaints(Today today) {
        if (today.stage == Unrest.COMPLAINING && Unrest.COMPLAINING.worseThan(today.before)) {
            today.strike(Kind.COMPLAINTS, today.contentment, List.of());
        }
    }

    /**
     * After {@link GovernanceSettings#famineAfterDays} hungry days in a row, one starves to death a
     * day (none under rationing), and one more leaves if the village is past complaining.
     */
    private static void famine(Today today) {
        if (today.facts.hungerDays() < today.settings.famineAfterDays()) {
            return;
        }
        var dead = today.decreed(Decree.RATIONING) ? List.<Inhabitant>of() : victims(today.village, 1);
        int leaving = today.contentment < LEAVING_BELOW ? today.village.shrinkPopulation(1).size() : 0;
        if (!dead.isEmpty() || leaving > 0) {
            today.strike(Kind.FAMINE, dead.size() + leaving, dead);
        }
    }

    /**
     * A rioting village riots now and then (not under martial law, never two days running): the mob
     * takes {@link GovernanceSettings#riotLossPercent} of its emeralds and of its most plentiful good.
     */
    private static void riot(Today today) {
        if (today.stage.worseThan(Unrest.COMPLAINING) && !today.decreed(Decree.MARTIAL_LAW)
                && today.day - today.lastRiotDay >= today.settings.riotCooldownDays()
                && today.random.nextInt(1000) < today.settings.riotPermille()) {
            var stock = today.village.stockpile();
            long lost = loot(today, EMERALD);
            var plenty = stock.snapshot().entrySet().stream()
                    .filter(entry -> !entry.getKey().equals(EMERALD))
                    .max(Map.Entry.<ResourceId, Long>comparingByValue().thenComparing(Map.Entry::getKey, Comparator.reverseOrder()));
            lost += plenty.map(entry -> loot(today, entry.getKey())).orElse(0L);
            today.lastRiotDay = today.day;
            today.strike(Kind.RIOT, lost, List.of());
        }
    }

    private static long loot(Today today, ResourceId good) {
        long amount = today.village.stockpile().amount(good) * today.settings.riotLossPercent() / 100;
        return today.village.stockpile().withdrawUpTo(good, amount);
    }

    /** Soldiers unpaid for {@link GovernanceSettings#desertAfterDays} days in a row: one deserts. */
    private static void desertion(Today today) {
        if (today.unpaidDays >= today.settings.desertAfterDays() && today.facts.soldiers() > 0) {
            today.unpaidDays = 0;
            today.strike(Kind.DESERTION, 1, List.of());
        }
    }

    /**
     * Days in a row under the rioting floor end in revolt: put down under martial law with soldiers
     * enough (some rebels fall, contentment is beaten back to a low calm), or the village throws its
     * king out.
     */
    private static void revolt(Today today) {
        today.lowDays = today.stage == Unrest.REVOLT ? today.lowDays + 1 : 0;
        if (today.lowDays < today.settings.revoltDays()) {
            return;
        }
        today.lowDays = 0;
        if (today.decreed(Decree.MARTIAL_LAW) && today.facts.soldiers() >= CRUSHERS) {
            var dead = victims(today.village, CRUSHED_DEAD);
            today.contentment = CRUSHED_TO;
            today.stage = Unrest.of(CRUSHED_TO);
            today.strike(Kind.REVOLT_CRUSHED, dead.size(), dead);
            return;
        }
        today.deposed = true;
        today.strike(Kind.REVOLT, today.village.population(), List.of());
    }

    /** The first {@code count} of the village's people outside its defense, by id: who falls. */
    private static List<Inhabitant> victims(Village village, int count) {
        return village.census().livingPeople().stream()
                .filter(person -> !person.inDefense())
                .sorted(Comparator.comparing(Inhabitant::id))
                .limit(count)
                .toList();
    }

    /** Why a decree cannot be made now; {@code GO} if it can. */
    public enum Verdict { GO, BUSY, NO_FOOD, NO_SOLDIERS }

    /**
     * The king decrees {@code decree} on {@code day}: one at a time; a feast needs two days of food
     * and eats one of them; martial law needs a soldier. {@code GO}: the feast is eaten and the decree
     * written in the chronicle; the caller puts {@link Reign#withDecree} in force.
     */
    public static Verdict decree(Reign reign, Village village, Diet diet, Decree decree, long day) {
        if (reign.decreeOn(day + 1).isPresent()) {
            return Verdict.BUSY;
        }
        long need = diet.dailyNeed(village.population());
        boolean feast = decree == Decree.FEAST;
        if (feast && diet.nutritionIn(village.stockpile()) < 2 * need) {
            return Verdict.NO_FOOD;
        }
        if (decree == Decree.MARTIAL_LAW && village.census().inDefense() == 0) {
            return Verdict.NO_SOLDIERS;
        }
        if (feast) {
            diet.eat(village.stockpile(), need);
        }
        village.life().chronicle().record(day, DECREED + decree.name().toLowerCase(Locale.ROOT), decree.days());
        return Verdict.GO;
    }
}
