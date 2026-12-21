package com.devscafe.citymustgrow.core.bandit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.power.Fighter;
import com.devscafe.citymustgrow.core.power.Strength;
import com.devscafe.citymustgrow.core.power.Valuables;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalDouble;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Encounters, bands, hideouts and raids (decision bandidos-e-desvantagem §3-§5). */
class BanditRulesTest {

    static final Fighter IRON_PLAYER = new Fighter(20, 15, 6, 1);
    static final Fighter FOOTMAN = new Fighter(24, 12, 7, 1);
    static final BanditSettings ON = BanditSettings.DEFAULT;
    static final long DAY = 24_000;

    static Traveller alone(long tick) {
        return new Traveller(tick, tick / DAY, 10, true, false, Strength.of(List.of(IRON_PLAYER)), Valuables.NONE, false,
                OptionalDouble.empty(), OptionalDouble.of(100), false);
    }

    static Traveller with(Traveller t, Strength party) {
        return new Traveller(t.tick(), t.day(), t.playedDays(), t.prey(), t.onVillageLand(), party, t.valuables(), t.night(),
                t.hutDistance(), t.villageDistance(), t.bandOut());
    }

    @Test
    void the_shipped_numbers() {
        assertThat(ON.enabled()).isTrue();
        assertThat(ON.graceDays()).isEqualTo(2);
        assertThat(ON.cooldownTicks()).isEqualTo(12_000);
        assertThat(ON.mostPerDay()).isEqualTo(2);
        assertThat(ON.basePermille()).isEqualTo(25);
        assertThat(ON.maxChancePermille()).isEqualTo(300);
        assertThatThrownBy(() -> new BanditSettings(true, -1, 0, 0, 0, 0, 1, 1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new BanditSettings(true, 0, 0, 0, 0, 1001, 1, 1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_lone_player_in_the_open_meets_them_at_the_decisions_odds() {
        var odds = EncounterOdds.of(alone(DAY * 10), Ledger.NONE, ON);
        assertThat(odds.spared()).isEmpty();
        // 25 per thousand, twice for a lone player.
        assertThat(odds.chance()).isCloseTo(0.05, within(1e-9));
    }

    @Test
    void the_weak_meet_them_more_and_the_strong_far_less() {
        assertThat(EncounterOdds.weakness(Strength.of(List.of(IRON_PLAYER)))).isEqualTo(2.0);
        assertThat(EncounterOdds.weakness(Strength.of(List.of(IRON_PLAYER, FOOTMAN)))).isCloseTo(1.11, within(0.01));
        assertThat(EncounterOdds.weakness(Strength.of(List.of(IRON_PLAYER, FOOTMAN, FOOTMAN, FOOTMAN, FOOTMAN))))
                .isCloseTo(0.18, within(0.01));
        // More company never makes them likelier.
        double last = Double.MAX_VALUE;
        for (int n = 0; n <= 8; n++) {
            var party = new ArrayList<Fighter>(List.of(IRON_PLAYER));
            party.addAll(Collections.nCopies(n, FOOTMAN));
            double chance = EncounterOdds.of(with(alone(DAY * 10), Strength.of(party)), Ledger.NONE, ON).chance();
            assertThat(chance).isLessThanOrEqualTo(last);
            last = chance;
        }
    }

    @Test
    void each_factor_raises_the_odds() {
        var base = alone(DAY * 10);
        double plain = EncounterOdds.of(base, Ledger.NONE, ON).chance();
        var night = new Traveller(base.tick(), base.day(), 10, true, false, base.party(), Valuables.NONE, true,
                OptionalDouble.empty(), OptionalDouble.of(100), false);
        assertThat(EncounterOdds.of(night, Ledger.NONE, ON).chance()).isCloseTo(plain * 1.5, within(1e-9));
        var wilds = new Traveller(base.tick(), base.day(), 10, true, false, base.party(), Valuables.NONE, false,
                OptionalDouble.empty(), OptionalDouble.of(300), false);
        assertThat(EncounterOdds.of(wilds, Ledger.NONE, ON).chance()).isCloseTo(plain * 1.25, within(1e-9));
        var rich = new Traveller(base.tick(), base.day(), 10, true, false, base.party(), new Valuables(192, 0, 0, 0, 0, 0), false,
                OptionalDouble.empty(), OptionalDouble.of(100), false);
        assertThat(EncounterOdds.of(rich, Ledger.NONE, ON).chance()).isCloseTo(plain * 1.5, within(1e-9));
        var atTheHut = new Traveller(base.tick(), base.day(), 10, true, false, base.party(), Valuables.NONE, false,
                OptionalDouble.of(0), OptionalDouble.of(100), false);
        assertThat(EncounterOdds.of(atTheHut, Ledger.NONE, ON).chance()).isCloseTo(plain * 3, within(1e-9));
        var halfway = new Traveller(base.tick(), base.day(), 10, true, false, base.party(), Valuables.NONE, false,
                OptionalDouble.of(80), OptionalDouble.of(100), false);
        assertThat(EncounterOdds.of(halfway, Ledger.NONE, ON).chance()).isCloseTo(plain * 2, within(1e-9));
        var past = new Traveller(base.tick(), base.day(), 10, true, false, base.party(), Valuables.NONE, false,
                OptionalDouble.of(160), OptionalDouble.of(100), false);
        assertThat(EncounterOdds.of(past, Ledger.NONE, ON).chance()).isCloseTo(plain, within(1e-9));
    }

    @Test
    void the_chance_never_passes_its_cap() {
        var worst = new Traveller(DAY * 10, 10, 10, true, false, Strength.of(List.of(new Fighter(2, 0, 1, 1))),
                new Valuables(5000, 0, 0, 0, 0, 0), true, OptionalDouble.of(0), OptionalDouble.empty(), false);
        assertThat(EncounterOdds.of(worst, Ledger.NONE, ON).chance()).isEqualTo(0.3);
    }

    @Test
    void who_is_spared_and_why() {
        var t = alone(DAY * 10);
        assertThat(EncounterOdds.of(t, Ledger.NONE, new BanditSettings(false, 2, 12_000, 2, 25, 300, 160, 192, 400, 5)).spared())
                .contains(EncounterOdds.Spared.OFF);
        var ghost = new Traveller(t.tick(), t.day(), 10, false, false, t.party(), t.valuables(), false, t.hutDistance(),
                t.villageDistance(), false);
        assertThat(EncounterOdds.of(ghost, Ledger.NONE, ON).spared()).contains(EncounterOdds.Spared.NOT_PREY);
        for (long played = 0; played < 2; played++) {
            var newcomer = new Traveller(t.tick(), t.day(), played, true, false, t.party(), t.valuables(), false,
                    t.hutDistance(), t.villageDistance(), false);
            assertThat(EncounterOdds.of(newcomer, Ledger.NONE, ON).spared()).contains(EncounterOdds.Spared.NEW_PLAYER);
        }
        var seasoned = new Traveller(t.tick(), t.day(), 2, true, false, t.party(), t.valuables(), false, t.hutDistance(),
                t.villageDistance(), false);
        assertThat(EncounterOdds.of(seasoned, Ledger.NONE, ON).spared()).isEmpty();
        var home = new Traveller(t.tick(), t.day(), 10, true, true, t.party(), t.valuables(), false, t.hutDistance(),
                t.villageDistance(), false);
        assertThat(EncounterOdds.of(home, Ledger.NONE, ON).spared()).contains(EncounterOdds.Spared.VILLAGE_LAND);
        var busy = new Traveller(t.tick(), t.day(), 10, true, false, t.party(), t.valuables(), false, t.hutDistance(),
                t.villageDistance(), true);
        assertThat(EncounterOdds.of(busy, Ledger.NONE, ON).spared()).contains(EncounterOdds.Spared.BAND_OUT);
        assertThat(EncounterOdds.of(t, Ledger.NONE.met(t.tick() - 11_999, t.day()), ON).spared())
                .contains(EncounterOdds.Spared.COOLDOWN);
        assertThat(EncounterOdds.of(t, Ledger.NONE.met(t.tick() - 12_000, t.day()), ON).spared()).isEmpty();
        var twice = Ledger.NONE.met(t.tick() - 30_000, t.day()).met(t.tick() - 15_000, t.day());
        assertThat(EncounterOdds.of(t, twice, ON).spared()).contains(EncounterOdds.Spared.BUDGET);
        assertThat(EncounterOdds.of(with(alone(t.tick() + DAY), t.party()), twice, ON).spared()).isEmpty();
    }

    @Test
    void a_new_player_is_spared_for_at_least_two_days() {
        // The user's rule, asserted literally: not by the constant the code reads.
        assertThat(BanditSettings.DEFAULT.graceDays()).isGreaterThanOrEqualTo(2);
        assertThat(BanditSettings.DEFAULT.mostPerDay()).isBetween(1, 3);
        assertThat(BanditSettings.DEFAULT.cooldownTicks()).isGreaterThanOrEqualTo(6_000);
    }

    @Test
    void the_ledger_counts_by_day() {
        var ledger = Ledger.NONE;
        assertThat(ledger.since(5)).isEqualTo(Long.MAX_VALUE);
        ledger = ledger.met(100, 1).met(200, 1);
        assertThat(ledger.on(1)).isEqualTo(2);
        assertThat(ledger.on(2)).isZero();
        assertThat(ledger.met(30_000, 2).on(2)).isEqualTo(1);
        assertThat(ledger.since(300)).isEqualTo(100);
    }

    @Test
    void the_roll_is_the_same_for_the_same_check_and_follows_the_chance() {
        var odds = new EncounterOdds.Odds(java.util.Optional.empty(), 0.05);
        assertThat(EncounterOdds.roll(odds, 7, 11, 1_200)).isEqualTo(EncounterOdds.roll(odds, 7, 11, 1_799));
        long met = IntStream.range(0, 20_000).filter(check -> EncounterOdds.roll(odds, 7, 11, check * EncounterOdds.CHECK_EVERY))
                .count();
        assertThat(met).isBetween(850L, 1150L);
        assertThat(EncounterOdds.roll(EncounterOdds.Odds.spared(EncounterOdds.Spared.COOLDOWN), 7, 11, 0)).isFalse();
        assertThat(EncounterOdds.roll(new EncounterOdds.Odds(java.util.Optional.empty(), 1), 7, 11, 0)).isTrue();
    }

    @Test
    void a_lone_player_meets_them_often_but_never_more_than_the_budget() {
        // A week of a lone player in the open, checked every thirty seconds as the server does.
        var ledger = Ledger.NONE;
        int encounters = 0;
        int mostInADay = 0;
        long shortestGap = Long.MAX_VALUE;
        long last = Long.MIN_VALUE;
        for (long tick = DAY * 10; tick < DAY * 17; tick += EncounterOdds.CHECK_EVERY) {
            var odds = EncounterOdds.of(alone(tick), ledger, ON);
            if (EncounterOdds.roll(odds, 42, 1, tick)) {
                encounters++;
                shortestGap = Math.min(shortestGap, last == Long.MIN_VALUE ? Long.MAX_VALUE : tick - last);
                last = tick;
                ledger = ledger.met(tick, tick / DAY);
                mostInADay = Math.max(mostInADay, ledger.on(tick / DAY));
            }
        }
        assertThat(encounters).isBetween(4, 14);
        assertThat(mostInADay).isLessThanOrEqualTo(2);
        assertThat(shortestGap).isGreaterThanOrEqualTo(12_000);
    }

    @Test
    void bands_grow_with_the_party_and_are_of_their_landscape() {
        for (int seed = 0; seed < 200; seed++) {
            var band = BanditBand.compose(Landscape.DESERT, 1, SimRandom.seeded(seed));
            assertThat(band).hasSizeBetween(2, 4).allMatch(kind -> kind == BanditKind.LOOTER || kind == BanditKind.DESERT_RAIDER);
            assertThat(BanditBand.compose(Landscape.PLAINS, 20, SimRandom.seeded(seed))).hasSize(BanditBand.MOST);
            assertThat(BanditBand.compose(Landscape.TAIGA, 6, SimRandom.seeded(seed))).hasSizeBetween(5, 7);
        }
        var seen = IntStream.range(0, 200).boxed().flatMap(seed -> BanditBand.compose(Landscape.TAIGA, 4, SimRandom.seeded(seed))
                .stream()).distinct().toList();
        assertThat(seen).containsExactlyInAnyOrder(BanditKind.LOOTER, BanditKind.FOREST_BANDIT, BanditKind.MOUNTAIN_BANDIT);
        assertThat(BanditBand.compose(Landscape.PLAINS, 3, SimRandom.seeded(5)))
                .isEqualTo(BanditBand.compose(Landscape.PLAINS, 3, SimRandom.seeded(5)));
    }

    @Test
    void a_hideout_is_kept_by_its_chief_and_raiders_come_in_twos_to_fours() {
        var garrison = BanditBand.garrison(Landscape.COAST, SimRandom.seeded(3));
        assertThat(garrison).hasSize(3).startsWith(BanditKind.CHIEF);
        assertThat(garrison.subList(1, 3)).allMatch(kind -> kind == BanditKind.LOOTER || kind == BanditKind.SEA_RAIDER);
        for (int seed = 0; seed < 100; seed++) {
            assertThat(BanditBand.raiders(Landscape.MOUNTAIN, SimRandom.seeded(seed))).hasSizeBetween(2, 4)
                    .doesNotContain(BanditKind.CHIEF);
        }
    }

    @Test
    void the_troops_are_personas_of_their_tier() {
        assertThat(BanditKind.LOOTER.persona().toString()).isEqualTo("citymustgrow:bandit/looter");
        assertThat(BanditKind.CHIEF.tier()).isEqualTo(4);
        assertThat(BanditKind.local(Landscape.PLAINS)).containsExactly(BanditKind.FOREST_BANDIT);
        assertThat(BanditKind.local(Landscape.COAST)).containsExactly(BanditKind.SEA_RAIDER);
        assertThat(java.util.Arrays.stream(Landscape.values()).allMatch(BanditKind.LOOTER::haunts)).isTrue();
        assertThat(java.util.Arrays.stream(Landscape.values()).noneMatch(BanditKind.CHIEF::haunts)).isTrue();
        // Stronger tiers are mightier.
        var kinds = BanditKind.values();
        for (var a : kinds) {
            for (var b : kinds) {
                if (a.tier() < b.tier()) {
                    assertThat(a.fighter().might()).as(a + " < " + b).isLessThan(b.fighter().might());
                }
            }
        }
    }

    @Test
    void hideouts_are_facts_of_the_world() {
        int found = 0;
        for (int rx = -6; rx <= 6; rx++) {
            for (int rz = -6; rz <= 6; rz++) {
                var site = HutSites.in(99, rx, rz);
                assertThat(site).isEqualTo(HutSites.in(99, rx, rz));
                if (site.isPresent()) {
                    found++;
                    var s = site.get();
                    assertThat(Math.floorDiv(s.x(), HutSites.REGION)).isEqualTo(rx);
                    assertThat(Math.floorDiv(s.z(), HutSites.REGION)).isEqualTo(rz);
                    assertThat(Math.floorMod(s.x(), HutSites.REGION)).isBetween(64, HutSites.REGION - 64);
                    assertThat(Math.hypot(s.x(), s.z())).isGreaterThanOrEqualTo(HutSites.FROM_ORIGIN);
                    assertThat(HutSites.near(99, s.x(), s.z(), 1)).containsExactly(s);
                }
            }
        }
        // About half of the 169 regions, fewer by those at the origin.
        assertThat(found).isBetween(60, 105);
        var near = HutSites.near(99, 2000, -3000, 1500);
        assertThat(near).isNotEmpty().allMatch(site -> site.distanceTo(2000, -3000) <= 1500);
        for (int i = 1; i < near.size(); i++) {
            assertThat(near.get(i).distanceTo(2000, -3000)).isGreaterThanOrEqualTo(near.get(i - 1).distanceTo(2000, -3000));
        }
        assertThat(HutSites.key(1, 2)).isNotEqualTo(HutSites.key(2, 1));
        // Where players start, never a hideout, in any world.
        for (long seed = 0; seed < 64; seed++) {
            assertThat(HutSites.near(seed, 0, 0, HutSites.FROM_ORIGIN - 1)).as("seed " + seed).isEmpty();
        }
    }

    @Test
    void villages_near_a_hideout_are_raided_more_and_young_ones_never() {
        assertThat(HutRaids.chance(0, ON)).isCloseTo(0.4, within(1e-9));
        assertThat(HutRaids.chance(96, ON)).isCloseTo(0.2, within(1e-9));
        assertThat(HutRaids.chance(192, ON)).isZero();
        long near = IntStream.range(0, 2000).filter(day -> HutRaids.raids(1, 2, 3, day, 20, 30, ON)).count();
        long far = IntStream.range(0, 2000).filter(day -> HutRaids.raids(1, 2, 3, day, 170, 30, ON)).count();
        assertThat(near).isBetween(620L, 820L);
        assertThat(far).isBetween(20L, 120L);
        assertThat(IntStream.range(0, 2000).filter(day -> HutRaids.raids(1, 2, 3, day, 0, 4, ON)).count()).isZero();
        assertThat(IntStream.range(0, 2000).filter(day -> HutRaids.raids(1, 2, 3, day, 0, 5, ON)).count()).isPositive();
        var off = new BanditSettings(false, 2, 12_000, 2, 25, 300, 160, 192, 400, 5);
        assertThat(IntStream.range(0, 200).filter(day -> HutRaids.raids(1, 2, 3, day, 0, 30, off)).count()).isZero();
        assertThat(HutRaids.raids(1, 2, 3, 7, 50, 30, ON)).isEqualTo(HutRaids.raids(1, 2, 3, 7, 50, 30, ON));
    }

    @Test
    void the_hut_stands_whole_with_its_door_chest_straw_and_fire() {
        for (long seed = 0; seed < 50; seed++) {
            var hut = HutPlan.of(seed, Landscape.TAIGA);
            assertThat(hut).isEqualTo(HutPlan.of(seed, Landscape.TAIGA));
            assertThat(hut.width()).isBetween(5, 7);
            assertThat(hut.depth()).isBetween(5, 6);
            assertThat(hut.wood()).isEqualTo(HutPlan.Wood.SPRUCE);
            int w = hut.width();
            int d = hut.depth();
            for (int y = 1; y <= HutPlan.WALL_HEIGHT; y++) {
                assertThat(hut.at(0, y, 0)).contains(HutPlan.Part.LOG);
                assertThat(hut.at(w - 1, y, d - 1)).contains(HutPlan.Part.LOG);
                assertThat(hut.at(0, y, 1)).contains(HutPlan.Part.PLANK);
            }
            // The doorway: two blocks of air in the south wall, under a plank lintel.
            assertThat(hut.at(w / 2, 1, d - 1)).contains(HutPlan.Part.AIR);
            assertThat(hut.at(w / 2, 2, d - 1)).contains(HutPlan.Part.AIR);
            assertThat(hut.at(w / 2, 3, d - 1)).contains(HutPlan.Part.PLANK);
            assertThat(hut.at(1, 1, 1)).contains(HutPlan.Part.CHEST);
            assertThat(hut.at(w - 2, 1, 1)).contains(HutPlan.Part.STRAW);
            assertThat(hut.at(w / 2, 1, d + 1)).contains(HutPlan.Part.CAMPFIRE);
            assertThat(hut.at(w / 2, 1, d)).isEmpty();
            assertThat(hut.at(1, HutPlan.WALL_HEIGHT + 1, 1)).contains(HutPlan.Part.ROOF);
            assertThat(hut.at(1, 0, 1)).contains(HutPlan.Part.FLOOR);
            var post = hut.post();
            assertThat(hut.at(post.x(), 1, post.z())).contains(HutPlan.Part.AIR);
            assertThat(hut.at(post.x(), 2, post.z())).contains(HutPlan.Part.AIR);
        }
        var widths = IntStream.range(0, 100).map(seed -> HutPlan.of(seed, Landscape.PLAINS).width()).distinct().count();
        assertThat(widths).isEqualTo(3);
    }

    @Test
    void every_landscape_has_its_wood() {
        assertThat(HutPlan.wood(Landscape.DESERT)).isEqualTo(HutPlan.Wood.ACACIA);
        assertThat(HutPlan.wood(Landscape.FOREST)).isEqualTo(HutPlan.Wood.DARK_OAK);
        assertThat(HutPlan.wood(Landscape.JUNGLE)).isEqualTo(HutPlan.Wood.JUNGLE);
        assertThat(HutPlan.wood(Landscape.CHERRY)).isEqualTo(HutPlan.Wood.BIRCH);
        assertThat(HutPlan.wood(Landscape.PLAINS)).isEqualTo(HutPlan.Wood.OAK);
    }
}
