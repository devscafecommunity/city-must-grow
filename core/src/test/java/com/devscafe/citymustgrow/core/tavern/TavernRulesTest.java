package com.devscafe.citymustgrow.core.tavern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.defense.troop.Culture;
import com.devscafe.citymustgrow.core.defense.troop.Troop;
import com.devscafe.citymustgrow.core.defense.troop.TroopLine;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** The tavern's rules (decision tavernas-e-mercenarios): who sits where, what they cost, who may join, pay day. */
class TavernRulesTest {

    static final VillageId NORTH = new VillageId(new UUID(1, 1));
    static final VillageId SOUTH = new VillageId(new UUID(2, 2));
    static final VillageId EAST = new VillageId(new UUID(3, 3));
    static final UUID ANA = new UUID(10, 1);
    static final UUID RUI = new UUID(10, 2);

    static ResourceId troopId(String culture, String name) {
        return ResourceId.of("citymustgrow", "troop/" + culture + "/" + name);
    }

    static Troop troop(String culture, String name, int tier, TroopLine line) {
        return new Troop(troopId(culture, name), ResourceId.of("citymustgrow", culture), tier, line, line == TroopLine.ARCHER,
                List.of(), 0, tier == 1 ? List.of() : List.of(new Price(ResourceId.parse("iron_ingot"), tier)));
    }

    static List<Troop> troops(String culture) {
        return List.of(troop(culture, "recruit", 1, TroopLine.RECRUIT), troop(culture, "militia", 2, TroopLine.MILITIA),
                troop(culture, "footman", 3, TroopLine.INFANTRY), troop(culture, "hunter", 3, TroopLine.ARCHER),
                troop(culture, "man_at_arms", 4, TroopLine.INFANTRY), troop(culture, "sergeant", 5, TroopLine.INFANTRY),
                troop(culture, "knight", 6, TroopLine.INFANTRY));
    }

    static Culture culture(String name, Landscape landscape) {
        return new Culture(ResourceId.of("citymustgrow", name), List.of(landscape), troopId(name, "recruit"),
                List.of(troopId(name, "footman")), troopId(name, "knight"), Map.of(), Map.of(), 0x3C5A8C, 0xD8B040);
    }

    static TroopTree tree() {
        var all = new ArrayList<Troop>();
        all.addAll(troops("plains"));
        all.addAll(troops("desert"));
        all.addAll(troops("taiga"));
        return new TroopTree(all, List.of(culture("plains", Landscape.PLAINS), culture("desert", Landscape.DESERT),
                culture("taiga", Landscape.TAIGA)));
    }

    static Companion companion(String id, int price, int minLevel, List<String> dislikes) {
        return new Companion(id, id.substring(0, 1).toUpperCase() + id.substring(1), ResourceId.of("citymustgrow", "taiga"),
                false, troopId("taiga", "footman"), 3, Map.of(Skill.COMBAT, 6), List.of("honourable"), price, 2, minLevel,
                List.of(), dislikes);
    }

    static Sheet sheet(Map<Skill, Integer> levels, List<String> perks) {
        var xp = new java.util.EnumMap<Skill, Long>(Skill.class);
        levels.forEach((skill, level) -> xp.put(skill, 50L * level * (level + 3) * 100));
        return new Sheet(xp, perks, Map.of());
    }

    // --- Terms ---

    @Test
    void the_base_prices_and_wages_rise_with_the_tier() {
        for (int tier = 2; tier <= 6; tier++) {
            assertThat(Terms.basePrice(tier)).isGreaterThan(Terms.basePrice(tier - 1));
            assertThat(Terms.baseWage(tier)).isGreaterThanOrEqualTo(Terms.baseWage(tier - 1));
        }
        assertThat(Terms.basePrice(3)).isEqualTo(12);
        assertThat(Terms.baseWage(3)).isEqualTo(2);
        assertThat(Terms.basePrice(99)).isEqualTo(Terms.basePrice(6));
        assertThat(Terms.basePrice(0)).isEqualTo(Terms.basePrice(1));
    }

    @Test
    void a_new_player_pays_full_price_and_leads_four() {
        var terms = Terms.of(Sheet.NEW, PerkTree.DEFAULT);
        assertThat(terms).isEqualTo(Terms.PLAIN);
        assertThat(terms.price(60)).isEqualTo(60);
        assertThat(terms.wage(2)).isEqualTo(2);
        assertThat(terms.cap()).isEqualTo(4);
    }

    @Test
    void trade_haggles_the_price_and_leadership_the_wages_and_the_size_of_the_retinue() {
        var terms = Terms.of(sheet(Map.of(Skill.TRADE, 10, Skill.LEADERSHIP, 6), List.of("haggler", "captain")), PerkTree.DEFAULT);
        // Trade 10 and the haggler's 150 basis points: 10 + 15 = 25 % off.
        assertThat(terms.hireDiscount()).isEqualTo(25);
        assertThat(terms.wageDiscount()).isEqualTo(6);
        // Four, three for six levels of Leadership, two for the captain's guard.
        assertThat(terms.cap()).isEqualTo(9);
        assertThat(terms.price(100)).isEqualTo(75);
        // Rounded up, and never free.
        assertThat(terms.price(3)).isEqualTo(3);
        assertThat(new Terms(30, 30, 4).wage(1)).isEqualTo(1);
        assertThat(terms.price(0)).isZero();
    }

    @Test
    void no_discount_passes_thirty_percent() {
        var master = Terms.of(sheet(Map.of(Skill.TRADE, 20, Skill.LEADERSHIP, 20), List.of("haggler", "merchant", "master_merchant")),
                PerkTree.DEFAULT);
        assertThat(master.hireDiscount()).isEqualTo(Terms.MAX_DISCOUNT);
        assertThat(master.wageDiscount()).isEqualTo(20);
        assertThat(master.price(100)).isEqualTo(70);
        assertThatThrownBy(() -> new Terms(31, 0, 4)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Terms(0, -1, 4)).isInstanceOf(IllegalArgumentException.class);
    }

    // --- The roster ---

    @Test
    void a_tavern_offers_three_bands_its_own_culture_first_and_one_from_elsewhere() {
        var tree = tree();
        var plains = tree.culture(ResourceId.of("citymustgrow", "plains"));
        for (long week = 0; week < 20; week++) {
            var bands = TavernRoster.bands(tree, plains, 3, 42L, NORTH, week);
            assertThat(bands).hasSize(TavernRoster.BANDS);
            assertThat(bands).extracting(MercenaryBand::index).containsExactly(0, 1, 2);
            assertThat(bands.get(0).troop().path()).startsWith("troop/plains/");
            assertThat(bands.get(1).troop().path()).doesNotStartWith("troop/plains/");
            assertThat(bands).allSatisfy(band -> {
                assertThat(band.tier()).isBetween(TavernRoster.LOWEST_TIER, 3);
                assertThat(band.count()).isBetween(1, 6);
            });
        }
    }

    @Test
    void the_same_week_gives_the_same_bands_and_the_bands_rotate_weekly() {
        var tree = tree();
        var plains = tree.culture(ResourceId.of("citymustgrow", "plains"));
        assertThat(TavernRoster.bands(tree, plains, 5, 42L, NORTH, 3)).isEqualTo(TavernRoster.bands(tree, plains, 5, 42L, NORTH, 3));
        var weeks = LongStream.range(0, 12).mapToObj(week -> TavernRoster.bands(tree, plains, 5, 42L, NORTH, week)).distinct().count();
        assertThat(weeks).isGreaterThan(6);
        // Another tavern, another world: other bands.
        assertThat(LongStream.range(0, 6).filter(week -> !TavernRoster.bands(tree, plains, 5, 42L, NORTH, week)
                .equals(TavernRoster.bands(tree, plains, 5, 42L, SOUTH, week))).count()).isPositive();
        assertThat(LongStream.range(0, 6).filter(week -> !TavernRoster.bands(tree, plains, 5, 42L, NORTH, week)
                .equals(TavernRoster.bands(tree, plains, 5, 43L, NORTH, week))).count()).isPositive();
    }

    @Test
    void a_richer_town_draws_better_swords_but_never_an_elite_of_the_top() {
        var tree = tree();
        var plains = tree.culture(ResourceId.of("citymustgrow", "plains"));
        assertThat(TavernRoster.highestTier(3)).isEqualTo(3);
        assertThat(TavernRoster.highestTier(1)).isEqualTo(TavernRoster.LOWEST_TIER);
        assertThat(TavernRoster.highestTier(6)).isEqualTo(5);
        var tiers = LongStream.range(0, 40).boxed()
                .flatMap(week -> TavernRoster.bands(tree, plains, 6, 7L, EAST, week).stream())
                .map(MercenaryBand::tier).distinct().sorted().toList();
        assertThat(tiers).containsExactly(2, 3, 4, 5);
        // The better they are, the fewer.
        var fives = LongStream.range(0, 40).boxed().flatMap(week -> TavernRoster.bands(tree, plains, 6, 7L, EAST, week).stream())
                .filter(band -> band.tier() == 5).toList();
        assertThat(fives).isNotEmpty().allMatch(band -> band.count() <= 2);
    }

    @Test
    void a_tree_with_no_cultures_gives_no_bands_and_a_lone_culture_hires_at_home() {
        assertThat(TavernRoster.bands(TroopTree.EMPTY, Optional.empty(), 3, 1L, NORTH, 0)).isEmpty();
        var lone = new TroopTree(troops("plains"), List.of(culture("plains", Landscape.PLAINS)));
        assertThat(TavernRoster.bands(lone, Optional.empty(), 3, 1L, NORTH, 0)).hasSize(3)
                .allMatch(band -> band.troop().path().startsWith("troop/plains/"));
    }

    @Test
    void a_band_costs_its_tier_times_its_men_and_pays_each_man() {
        var band = new MercenaryBand(0, troopId("plains", "footman"), 3, 4);
        assertThat(band.price(Terms.PLAIN)).isEqualTo(48);
        assertThat(band.wage(Terms.PLAIN)).isEqualTo(2);
        assertThat(band.price(new Terms(25, 0, 4))).isEqualTo(36);
        assertThatThrownBy(() -> new MercenaryBand(0, troopId("plains", "footman"), 3, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_week_turns_every_seven_days() {
        assertThat(Week.of(0)).isZero();
        assertThat(Week.of(6)).isZero();
        assertThat(Week.of(7)).isEqualTo(1);
        assertThat(Week.of(-1)).isEqualTo(-1);
    }

    // --- Whereabouts ---

    @Test
    void every_free_companion_sits_in_exactly_one_tavern_and_never_more_than_two_together() {
        var companions = List.of(companion("borcha", 10, 1, List.of()), companion("deshavi", 10, 1, List.of()),
                companion("firentis", 10, 1, List.of()), companion("jeremus", 10, 1, List.of()),
                companion("ymira", 10, 1, List.of()));
        var taverns = List.of(NORTH, SOUTH, EAST);
        for (long week = 0; week < 10; week++) {
            var seats = Whereabouts.of(companions, Set.of(), taverns, 5L, week);
            var seated = seats.values().stream().flatMap(List::stream).toList();
            assertThat(seated).containsExactlyInAnyOrderElementsOf(companions);
            assertThat(seats.values()).allMatch(sitting -> sitting.size() <= Whereabouts.PER_TAVERN);
        }
        // They move about the taverns as the weeks go.
        var borcha = companions.getFirst();
        var places = LongStream.range(0, 20).mapToObj(week -> Whereabouts.of(borcha, companions, Set.of(), taverns, 5L, week))
                .distinct().count();
        assertThat(places).isGreaterThan(1);
    }

    @Test
    void a_companion_someone_has_sits_in_no_tavern_and_the_rest_are_on_the_road_when_the_taverns_are_full() {
        var companions = List.of(companion("borcha", 10, 1, List.of()), companion("deshavi", 10, 1, List.of()),
                companion("firentis", 10, 1, List.of()));
        var seats = Whereabouts.of(companions, Set.of("borcha"), List.of(NORTH), 5L, 0);
        assertThat(seats.get(NORTH)).extracting(Companion::id).containsExactly("deshavi", "firentis");
        assertThat(Whereabouts.of(companions.getFirst(), companions, Set.of("borcha"), List.of(NORTH), 5L, 0)).isEmpty();
        var crowded = List.of(companion("a", 1, 1, List.of()), companion("b", 1, 1, List.of()), companion("c", 1, 1, List.of()));
        assertThat(Whereabouts.of(crowded, Set.of(), List.of(NORTH), 5L, 0).get(NORTH)).hasSize(2);
        assertThat(Whereabouts.of(crowded, Set.of(), List.of(), 5L, 0)).isEmpty();
        // The same tavern named twice is one tavern.
        assertThat(Whereabouts.of(crowded, Set.of(), List.of(NORTH, NORTH), 5L, 0)).hasSize(1);
    }

    // --- Hiring ---

    @Test
    void a_band_is_hired_only_if_it_is_there_fits_and_is_paid_for() {
        assertThat(Hiring.band(new Hiring.BandAsk(true, 3, 4, 30, 30))).isEqualTo(Hiring.Verdict.OK);
        assertThat(Hiring.band(new Hiring.BandAsk(false, 3, 4, 30, 30))).isEqualTo(Hiring.Verdict.GONE);
        assertThat(Hiring.band(new Hiring.BandAsk(true, 5, 4, 30, 30))).isEqualTo(Hiring.Verdict.FULL);
        assertThat(Hiring.band(new Hiring.BandAsk(true, 4, 4, 30, 29))).isEqualTo(Hiring.Verdict.PURSE);
    }

    @Test
    void a_companion_joins_one_player_only_once_and_on_their_terms() {
        var borcha = companion("borcha", 20, 3, List.of("deshavi"));
        var deshavi = companion("deshavi", 10, 1, List.of());
        var empty = Retinue.NONE;
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.empty(), ANA, empty, 4, 3, 20))).isEqualTo(Hiring.Verdict.OK);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.of(RUI), ANA, empty, 4, 3, 99))).isEqualTo(Hiring.Verdict.TAKEN);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.of(ANA), ANA, empty, 4, 3, 99)))
                .isEqualTo(Hiring.Verdict.WITH_YOU);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.empty(), ANA, empty.recruit(borcha, 0), 4, 3, 99)))
                .isEqualTo(Hiring.Verdict.WITH_YOU);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.empty(), ANA, empty, 4, 2, 99))).isEqualTo(Hiring.Verdict.LEVEL);
        var full = empty.hire(troopId("plains", "footman"), 4, 1, 0);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.empty(), ANA, full, 4, 3, 99))).isEqualTo(Hiring.Verdict.FULL);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.empty(), ANA, empty.recruit(deshavi, 0), 4, 3, 99)))
                .isEqualTo(Hiring.Verdict.DISLIKES);
        assertThat(Hiring.companion(new Hiring.CompanionAsk(borcha, Optional.empty(), ANA, empty, 4, 3, 19))).isEqualTo(Hiring.Verdict.PURSE);
    }

    // --- The retinue and pay day ---

    @Test
    void a_retinue_numbers_its_mercenaries_and_knows_its_companions() {
        var borcha = companion("borcha", 20, 1, List.of());
        var retinue = Retinue.NONE.hire(troopId("plains", "footman"), 2, 2, 5).recruit(borcha, 6)
                .hire(troopId("desert", "hunter"), 1, 1, 6);
        assertThat(retinue.members()).extracting(Retinue.Member::id).containsExactly("m0", "m1", "borcha", "m2");
        assertThat(retinue.paidUntil()).isEqualTo(5);
        assertThat(retinue.dailyWages()).isEqualTo(2 + 2 + 2 + 1);
        assertThat(retinue.has("borcha")).isTrue();
        assertThat(retinue.has("m0")).isFalse();
        assertThat(retinue.without("borcha").has("borcha")).isFalse();
        assertThat(retinue.member("m2")).map(Retinue.Member::troop).hasValue(troopId("desert", "hunter"));
        assertThatThrownBy(() -> new Retinue(List.of(retinue.members().getFirst(), retinue.members().getFirst()), 0, 3))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pay_day_pays_each_day_owed_and_who_is_not_paid_leaves() {
        var retinue = Retinue.NONE.hire(troopId("plains", "footman"), 3, 2, 10);
        // Nothing owed the day they joined.
        assertThat(Payroll.settle(retinue, 10, 0).left()).isEmpty();
        // A day on: six emeralds pay the three.
        var paid = Payroll.settle(retinue, 11, 6);
        assertThat(paid.paid()).isEqualTo(6);
        assertThat(paid.left()).isEmpty();
        assertThat(paid.retinue().paidUntil()).isEqualTo(11);
        // Five pay two: the last to join leaves.
        var short1 = Payroll.settle(retinue, 11, 5);
        assertThat(short1.paid()).isEqualTo(4);
        assertThat(short1.left()).extracting(Retinue.Member::id).containsExactly("m2");
        assertThat(short1.retinue().members()).extracting(Retinue.Member::id).containsExactly("m0", "m1");
        // An empty purse: everyone leaves.
        var broke = Payroll.settle(retinue, 11, 0);
        assertThat(broke.retinue().members()).isEmpty();
        assertThat(broke.left()).hasSize(3);
    }

    @Test
    void days_away_are_owed_at_most_two_and_an_empty_retinue_owes_nothing() {
        var retinue = Retinue.NONE.hire(troopId("plains", "footman"), 1, 3, 0);
        assertThat(Payroll.daysOwed(retinue, 1)).isEqualTo(1);
        assertThat(Payroll.daysOwed(retinue, 30)).isEqualTo(Payroll.MOST_DAYS_OWED);
        assertThat(Payroll.settle(retinue, 30, 100).paid()).isEqualTo(6);
        assertThat(Payroll.daysOwed(Retinue.NONE, 30)).isZero();
        assertThat(Payroll.settle(Retinue.NONE, 30, 100).paid()).isZero();
    }

    @Test
    void a_companion_is_written_whole_or_refused() {
        var borcha = companion("borcha", 20, 1, List.of());
        assertThat(borcha.skill(Skill.COMBAT)).isEqualTo(6);
        assertThat(borcha.skill(Skill.TRADE)).isZero();
        assertThatThrownBy(() -> new Companion("Bad Id", "X", ResourceId.of("citymustgrow", "taiga"), false,
                troopId("taiga", "footman"), 1, Map.of(), List.of(), 1, 1, 1, List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Companion("x", "X", ResourceId.of("citymustgrow", "taiga"), false,
                troopId("taiga", "footman"), 1, Map.of(Skill.COMBAT, 21), List.of(), 1, 1, 1, List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Companion("x", "X", ResourceId.of("citymustgrow", "taiga"), false,
                troopId("taiga", "footman"), 1, Map.of(), List.of(), 1, 1, 1, List.of(), List.of("x")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Companion("x", "X", ResourceId.of("citymustgrow", "taiga"), false,
                troopId("taiga", "footman"), 0, Map.of(), List.of(), 1, 1, 1, List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
