package com.devscafe.citymustgrow.core.governance;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Decision direito-de-reinar §5: a royal village takes its king's rule day by day. */
class ReigningTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId LOG = ResourceId.parse("oak_log");
    private static final Diet DIET = new Diet(java.util.Map.of(BREAD, 4), 2);
    private static final GovernanceSettings SETTINGS = GovernanceSettings.DEFAULT;
    private static final ResourceId GUARD = ResourceId.parse("citymustgrow:guard");
    private static final UUID KING = new UUID(7, 7);

    private final Village village = Village.found(new VillageId(new UUID(0, 42)),
            VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Coroa Teste", 1L, 0L);

    private Reign crowned() {
        village.growPopulation(10);
        return Reign.crowned(village.id(), KING, "Rei", 0, SETTINGS);
    }

    /** Bread for {@code days} days of the village as it is. */
    private void feed(int days) {
        village.stockpile().deposit(BREAD, DIET.dailyNeed(village.population()) * days / 4);
    }

    private void soldiers(int count) {
        village.census().livingPeople().stream().limit(count)
                .forEach(person -> village.census().enlist(person.id(), GUARD, Optional.empty()));
    }

    private Reigning.Day take(Reign reign, long day) {
        village.markSimulatedUntil(day * GameTime.TICKS_PER_DAY);
        return Reigning.day(reign, village, DIET, day, SETTINGS, SimRandom.seeded(1).fork(day));
    }

    /** Takes the days {@code from} to {@code to}; the reign after the last (empty if deposed). */
    private Optional<Reign> live(Reign start, long from, long to) {
        var reign = Optional.of(start);
        for (long day = from; day <= to && reign.isPresent(); day++) {
            reign = take(reign.get(), day).reign();
        }
        return reign;
    }

    private long told(String key) {
        return village.life().chronicle().entries().stream().filter(entry -> entry.key().equals(key)).count();
    }

    @Test
    void a_fed_peaceful_untaxed_guarded_village_grows_content() {
        var reign = crowned();
        soldiers(3);
        feed(40);
        village.stockpile().deposit(Reigning.EMERALD, 40);
        var day = take(reign, 1);
        // Food for 7+ days +2, peace +1, no tax +1, paid 0, no decree 0.
        assertThat(day.factors()).containsEntry(Factor.FOOD, 2).containsEntry(Factor.SAFETY, 1).containsEntry(Factor.TAXES, 1)
                .containsEntry(Factor.WAGES, 0).containsEntry(Factor.DECREE, 0);
        assertThat(day.reign().orElseThrow().contentment()).isEqualTo(SETTINGS.startContentment() + 4);
        assertThat(day.events()).isEmpty();
    }

    @Test
    void a_day_already_taken_changes_nothing() {
        var reign = crowned();
        feed(10);
        var first = take(reign, 1).reign().orElseThrow();
        var again = take(first, 1);
        assertThat(again.reign()).contains(first);
        assertThat(again.factors()).isEmpty();
    }

    @Test
    void the_tax_goes_into_the_kings_purse_out_of_the_villages_emeralds() {
        var reign = crowned().withTax(Tax.HIGH);
        feed(40);
        village.stockpile().deposit(Reigning.EMERALD, 50);
        var after = live(reign, 1, 10).orElseThrow();
        // Ten people at 0.2 a day: 2 a day, 20 in ten days; nobody serves, so no wages.
        assertThat(after.purse()).isEqualTo(20);
        assertThat(village.stockpile().amount(Reigning.EMERALD)).isEqualTo(30);
        assertThat(after.collected().purse()).isZero();
    }

    @Test
    void soldiers_are_paid_from_the_village_then_from_the_purse_and_unpaid_ones_grumble_then_desert() {
        var reign = crowned();
        soldiers(5);
        feed(60);
        // Five soldiers at 0.2 a day: 1 emerald a day. The village has 1, the purse 1: two days paid.
        village.stockpile().deposit(Reigning.EMERALD, 1);
        reign = new Reign(reign.village(), KING, "Rei", 0, 60, Unrest.CONTENT, Tax.NONE, Optional.empty(), 0, 1, 0, 0,
                Reign.NEVER, 0, Reign.FREE);
        var first = take(reign, 10);
        assertThat(first.factors()).containsEntry(Factor.WAGES, 0);
        assertThat(village.stockpile().amount(Reigning.EMERALD)).isZero();
        var second = take(first.reign().orElseThrow(), 11);
        assertThat(second.factors()).containsEntry(Factor.WAGES, 0);
        assertThat(second.reign().orElseThrow().purse()).isZero();
        var r = second.reign().orElseThrow();
        for (long day = 12; day < 12 + SETTINGS.desertAfterDays() - 1; day++) {
            var unpaid = take(r, day);
            assertThat(unpaid.factors()).containsEntry(Factor.WAGES, Factor.UNPAID);
            assertThat(unpaid.events()).isEmpty();
            r = unpaid.reign().orElseThrow();
        }
        var deserts = take(r, 12 + SETTINGS.desertAfterDays() - 1);
        assertThat(deserts.events()).extracting(Reigning.Event::kind).containsExactly(Reigning.Kind.DESERTION);
        assertThat(deserts.reign().orElseThrow().unpaidDays()).isZero();
        assertThat(told("realm_desertion")).isEqualTo(1);
    }

    @Test
    void the_food_table_reads_hunger_first_then_the_days_the_granary_lasts() {
        var base = new Facts(10, 0, 0, 0, 0, 1, 10);
        assertThat(food(base)).isEqualTo(2);
        assertThat(food(new Facts(7, 0, 0, 0, 0, 1, 10))).isEqualTo(2);
        assertThat(food(new Facts(6, 0, 0, 0, 0, 1, 10))).isEqualTo(1);
        assertThat(food(new Facts(3, 0, 0, 0, 0, 1, 10))).isEqualTo(1);
        assertThat(food(new Facts(2, 0, 0, 0, 0, 1, 10))).isEqualTo(-2);
        assertThat(food(new Facts(0, 0, 0, 0, 0, 1, 10))).isEqualTo(-4);
        assertThat(food(new Facts(10, 1, 0, 0, 0, 1, 10))).isEqualTo(-6);
        assertThat(Factor.all(new Facts(0, 2, 0, 0, 0, 1, 10), Tax.NONE, Optional.of(Decree.RATIONING), true))
                .containsEntry(Factor.FOOD, Factor.RATIONED_FLOOR).containsEntry(Factor.DECREE, Decree.RATIONING.mood());
    }

    private static int food(Facts facts) {
        return Factor.all(facts, Tax.NONE, Optional.empty(), true).get(Factor.FOOD);
    }

    @Test
    void the_safety_table_adds_every_row_that_holds() {
        assertThat(safety(new Facts(10, 0, 0, 0, 0, 2, 10))).isEqualTo(1);
        assertThat(safety(new Facts(10, 0, 0, 3, 0, 2, 10))).isEqualTo(1);
        assertThat(safety(new Facts(10, 0, 1, 0, 0, 2, 10))).isEqualTo(-3);
        assertThat(safety(new Facts(10, 0, 0, 0, 2, 2, 10))).isEqualTo(-1);
        assertThat(safety(new Facts(10, 0, 1, 0, 2, 0, 10))).isEqualTo(-6);
        assertThat(safety(new Facts(10, 0, 0, 0, 0, 0, 10))).isEqualTo(-1);
    }

    private static int safety(Facts facts) {
        return Factor.all(facts, Tax.NONE, Optional.empty(), true).get(Factor.SAFETY);
    }

    @Test
    void the_first_days_are_spared_contentment_stays_calm_and_nothing_strikes() {
        var reign = crowned().withTax(Tax.HIGH);
        // No food at all, hungry, killings: the worst a village can have.
        for (int i = 0; i < 5; i++) {
            village.life().hungryDay();
        }
        village.markSimulatedUntil(GameTime.TICKS_PER_DAY);
        village.witness(Incidents.Kind.VILLAGERS_KILLED, 3);
        var after = live(reign, 1, SETTINGS.graceDays() - 1);
        assertThat(after).isPresent();
        assertThat(after.get().contentment()).isEqualTo(Unrest.CALM.floor());
        assertThat(village.life().chronicle().entries()).extracting(Chronicle.Entry::key).noneMatch(key -> key.startsWith("realm_"));
        assertThat(village.population()).isEqualTo(10);
    }

    @Test
    void a_village_falling_to_complaining_complains_once() {
        var reign = crowned().withContentment(Unrest.CALM.floor() + 2).withTax(Tax.HIGH);
        feed(1);
        var after = live(reign, 20, 21).orElseThrow();
        assertThat(after.stage()).isEqualTo(Unrest.COMPLAINING);
        assertThat(told("realm_complaints")).isEqualTo(1);
    }

    @Test
    void a_long_famine_starves_one_a_day_and_drives_the_unhappy_out_but_rationing_spares_the_lives() {
        var reign = crowned().withContentment(Unrest.COMPLAINING.floor() - 1);
        soldiers(1);
        for (int i = 0; i < SETTINGS.famineAfterDays(); i++) {
            village.life().hungryDay();
        }
        village.census().livingPeople().forEach(person -> village.census().bind(person.id(), person.id().value()));
        var day = take(reign, 30);
        var famine = day.events().stream().filter(event -> event.kind() == Reigning.Kind.FAMINE).findFirst().orElseThrow();
        assertThat(famine.dead()).hasSize(1);
        assertThat(famine.bodies()).containsExactly(famine.dead().getFirst().value());
        assertThat(famine.amount()).isEqualTo(2);
        assertThat(village.population()).isEqualTo(8);
        assertThat(village.census().find(famine.dead().getFirst()).filter(Inhabitant::living)).isEmpty();
        // The soldier is not who starves.
        assertThat(village.census().inDefense()).isEqualTo(1);

        var rationed = take(day.reign().orElseThrow().withDecree(Decree.RATIONING, 30), 31);
        var spared = rationed.events().stream().filter(event -> event.kind() == Reigning.Kind.FAMINE).findFirst().orElseThrow();
        assertThat(spared.dead()).isEmpty();
        assertThat(spared.amount()).isEqualTo(1);
    }

    @Test
    void a_short_hunger_is_no_famine() {
        var reign = crowned();
        for (int i = 0; i < SETTINGS.famineAfterDays() - 1; i++) {
            village.life().hungryDay();
        }
        assertThat(take(reign, 30).events()).extracting(Reigning.Event::kind).doesNotContain(Reigning.Kind.FAMINE);
        assertThat(village.population()).isEqualTo(10);
    }

    @Test
    void a_rioting_village_riots_now_and_then_never_two_days_running_and_never_under_martial_law() {
        var reign = crowned().withContentment(Unrest.RIOTING.floor() + 8);
        soldiers(3);
        feed(60);
        village.stockpile().deposit(Reigning.EMERALD, 100);
        village.stockpile().deposit(LOG, 500);
        long riots = 0;
        long lastRiot = Reign.NEVER;
        var r = reign;
        for (long day = 100; day < 160; day++) {
            r = r.withContentment(Unrest.RIOTING.floor() + 8);
            var taken = take(r, day);
            if (taken.events().stream().anyMatch(event -> event.kind() == Reigning.Kind.RIOT)) {
                assertThat(day - lastRiot).isGreaterThanOrEqualTo(SETTINGS.riotCooldownDays());
                lastRiot = day;
                riots++;
            }
            r = taken.reign().orElseThrow();
        }
        // Some riots, never every day (a 35% chance, two days apart at least).
        assertThat(riots).isBetween(5L, 25L);
        assertThat(village.stockpile().amount(LOG)).isLessThan(500);
        assertThat(village.stockpile().amount(Reigning.EMERALD)).isLessThan(100);

        long logs = village.stockpile().amount(LOG);
        var calm = r;
        for (long day = 200; day < 230; day++) {
            calm = calm.withContentment(Unrest.RIOTING.floor() + 8).withDecree(Decree.MARTIAL_LAW, day - 1);
            var taken = take(calm, day);
            assertThat(taken.events()).extracting(Reigning.Event::kind).doesNotContain(Reigning.Kind.RIOT);
            calm = taken.reign().orElseThrow();
        }
        assertThat(village.stockpile().amount(LOG)).isEqualTo(logs);
    }

    @Test
    void a_riot_takes_a_fifth_of_the_emeralds_and_of_the_most_plentiful_good() {
        var settings = new GovernanceSettings(true, 0, 160, 1, 60, 3, 1000, 2, 20, 3, 3, 0);
        village.growPopulation(10);
        village.stockpile().deposit(Reigning.EMERALD, 100);
        village.stockpile().deposit(LOG, 50);
        village.stockpile().deposit(BREAD, 10);
        var reign = Reign.crowned(village.id(), KING, "Rei", 0, settings).withContentment(15);
        village.markSimulatedUntil(50 * GameTime.TICKS_PER_DAY);
        var day = Reigning.day(reign, village, DIET, 50, settings, SimRandom.seeded(3));
        assertThat(day.events()).extracting(Reigning.Event::kind).contains(Reigning.Kind.RIOT);
        assertThat(village.stockpile().amount(Reigning.EMERALD)).isEqualTo(80);
        assertThat(village.stockpile().amount(LOG)).isEqualTo(40);
        assertThat(village.stockpile().amount(BREAD)).isEqualTo(10);
    }

    @Test
    void days_in_revolt_throw_the_king_out() {
        var reign = crowned().withContentment(0).withTax(Tax.HIGH);
        var after = live(reign, 50, 50 + SETTINGS.revoltDays() - 2);
        assertThat(after).isPresent();
        assertThat(after.get().lowDays()).isEqualTo(SETTINGS.revoltDays() - 1);
        var last = take(after.get(), 50 + SETTINGS.revoltDays() - 1);
        assertThat(last.deposed()).isTrue();
        assertThat(last.events()).extracting(Reigning.Event::kind).contains(Reigning.Kind.REVOLT);
        assertThat(told("realm_revolt")).isEqualTo(1);
    }

    @Test
    void martial_law_with_soldiers_enough_puts_a_revolt_down_but_one_soldier_is_not_enough() {
        var reign = crowned().withContentment(0);
        soldiers(Reigning.CRUSHERS);
        var r = reign.withDecree(Decree.MARTIAL_LAW, 49);
        Reigning.Day day = null;
        for (long d = 50; d < 50 + SETTINGS.revoltDays(); d++) {
            day = take(r.withContentment(0), d);
            r = day.reign().orElseThrow();
            if (d - 49 >= Decree.MARTIAL_LAW.days()) {
                r = r.withDecree(Decree.MARTIAL_LAW, d);
            }
        }
        assertThat(day.events()).extracting(Reigning.Event::kind).contains(Reigning.Kind.REVOLT_CRUSHED);
        assertThat(day.reign().orElseThrow().contentment()).isEqualTo(Reigning.CRUSHED_TO);
        assertThat(village.population()).isEqualTo(10 - Reigning.CRUSHED_DEAD);

        var lone = Village.found(new VillageId(new UUID(0, 43)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Só", 1L, 0L);
        lone.growPopulation(10);
        lone.census().enlist(lone.census().livingPeople().getFirst().id(), GUARD, Optional.empty());
        var weak = Reign.crowned(lone.id(), KING, "Rei", 0, SETTINGS).withContentment(0).withDecree(Decree.MARTIAL_LAW, 49);
        Reigning.Day end = null;
        for (long d = 50; d < 50 + SETTINGS.revoltDays(); d++) {
            lone.markSimulatedUntil(d * GameTime.TICKS_PER_DAY);
            end = Reigning.day(weak.withContentment(0), lone, DIET, d, SETTINGS, SimRandom.seeded(1));
            weak = end.reign().orElse(weak);
        }
        assertThat(end.deposed()).isTrue();
    }

    @Test
    void decrees_go_one_at_a_time_a_feast_eats_a_day_of_food_and_martial_law_needs_soldiers() {
        var reign = crowned();
        assertThat(Reigning.decree(reign, village, DIET, Decree.FEAST, 5)).isEqualTo(Reigning.Verdict.NO_FOOD);
        feed(3);
        long before = DIET.nutritionIn(village.stockpile());
        assertThat(Reigning.decree(reign, village, DIET, Decree.FEAST, 5)).isEqualTo(Reigning.Verdict.GO);
        assertThat(DIET.nutritionIn(village.stockpile())).isEqualTo(before - DIET.dailyNeed(10));
        assertThat(told("realm_decree_feast")).isEqualTo(1);
        var feasting = reign.withDecree(Decree.FEAST, 5);
        assertThat(feasting.decreeOn(6)).contains(Decree.FEAST);
        assertThat(feasting.decreeOn(7)).isEmpty();
        assertThat(Reigning.decree(feasting, village, DIET, Decree.RATIONING, 5)).isEqualTo(Reigning.Verdict.BUSY);
        assertThat(Reigning.decree(feasting, village, DIET, Decree.RATIONING, 6)).isEqualTo(Reigning.Verdict.GO);
        assertThat(Reigning.decree(reign, village, DIET, Decree.MARTIAL_LAW, 5)).isEqualTo(Reigning.Verdict.NO_SOLDIERS);
        soldiers(1);
        assertThat(Reigning.decree(reign, village, DIET, Decree.MARTIAL_LAW, 5)).isEqualTo(Reigning.Verdict.GO);
    }

    @Test
    void a_feast_cheers_the_day_after_it_is_decreed() {
        var reign = crowned().withContentment(30);
        feed(40);
        soldiers(1);
        village.stockpile().deposit(Reigning.EMERALD, 10);
        var day = take(reign.withDecree(Decree.FEAST, 19), 20);
        assertThat(day.factors()).containsEntry(Factor.DECREE, Decree.FEAST.mood());
        assertThat(Reigning.outlook(day.reign().orElseThrow(), village, DIET, 20, SETTINGS)).containsEntry(Factor.DECREE, 0);
    }

    @Test
    void contentment_stays_within_naught_and_a_hundred() {
        var reign = crowned().withContentment(100);
        feed(60);
        soldiers(1);
        village.stockpile().deposit(Reigning.EMERALD, 100);
        assertThat(take(reign, 20).reign().orElseThrow().contentment()).isEqualTo(100);
        assertThat(reign.withContentment(-5).contentment()).isZero();
    }
}
