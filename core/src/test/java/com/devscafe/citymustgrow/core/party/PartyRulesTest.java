package com.devscafe.citymustgrow.core.party;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.defense.troop.Culture;
import com.devscafe.citymustgrow.core.defense.troop.Troop;
import com.devscafe.citymustgrow.core.defense.troop.TroopLine;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.tavern.Companion;
import com.devscafe.citymustgrow.core.tavern.Payroll;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.tavern.Terms;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** The caravan master's rules (decision mestre-da-caravana): orders, wages kept, growth, promotion and prisoners. */
class PartyRulesTest {

    static final ResourceId RECRUIT = ResourceId.of("citymustgrow", "troop/plains/recruit");
    static final ResourceId MILITIA = ResourceId.of("citymustgrow", "troop/plains/militia");
    static final ResourceId FOOTMAN = ResourceId.of("citymustgrow", "troop/plains/footman");
    static final ResourceId HUNTER = ResourceId.of("citymustgrow", "troop/plains/hunter");
    static final ResourceId LOOTER = ResourceId.of("citymustgrow", "bandit/looter");

    static TroopTree tree() {
        var plains = ResourceId.of("citymustgrow", "plains");
        var troops = List.of(
                new Troop(RECRUIT, plains, 1, TroopLine.RECRUIT, false, List.of(MILITIA), 40, List.of()),
                new Troop(MILITIA, plains, 2, TroopLine.MILITIA, false, List.of(FOOTMAN, HUNTER), 90,
                        List.of(new Price(ResourceId.parse("iron_ingot"), 2))),
                new Troop(FOOTMAN, plains, 3, TroopLine.INFANTRY, false, List.of(), 0, List.of()),
                new Troop(HUNTER, plains, 3, TroopLine.ARCHER, true, List.of(), 0, List.of()));
        var culture = new Culture(plains, List.of(Landscape.PLAINS), RECRUIT, List.of(FOOTMAN), FOOTMAN, Map.of(), Map.of(),
                0x3C5A8C, 0xD8B040);
        return new TroopTree(troops, List.of(culture));
    }

    static Companion osk() {
        return new Companion("osk", "Osk", ResourceId.of("citymustgrow", "taiga"), false, FOOTMAN, 3,
                Map.of(Skill.COMBAT, 10, Skill.RIDING, 3), List.of("gruff"), 60, 4, 3, List.of(), List.of());
    }

    // --- Orders and wages ---

    @Test
    void everyone_follows_until_told_otherwise() {
        assertThat(Party.NONE.stance("m0")).isEqualTo(Stance.FOLLOW);
        var told = Party.NONE.order("m0", Stance.WAIT);
        assertThat(told.stance("m0")).isEqualTo(Stance.WAIT);
        assertThat(told.order("m0", Stance.FOLLOW).stances()).doesNotContainKey("m0");
        assertThat(told.stance("m1")).isEqualTo(Stance.FOLLOW);
    }

    @Test
    void only_a_stashed_member_has_no_body_and_only_a_follower_walks_after_the_player() {
        assertThat(Stance.FOLLOW.bodied()).isTrue();
        assertThat(Stance.WAIT.bodied()).isTrue();
        assertThat(Stance.STASHED.bodied()).isFalse();
        assertThat(Stance.FOLLOW.walks()).isTrue();
        assertThat(Stance.WAIT.walks()).isFalse();
        assertThat(Stance.STASHED.walks()).isFalse();
    }

    @Test
    void a_stashed_member_is_paid_half_rounded_up_and_never_for_free() {
        assertThat(Stance.STASHED.wage(4)).isEqualTo(2);
        assertThat(Stance.STASHED.wage(3)).isEqualTo(2);
        assertThat(Stance.STASHED.wage(1)).isEqualTo(1);
        assertThat(Stance.STASHED.wage(0)).isZero();
        assertThat(Stance.FOLLOW.wage(3)).isEqualTo(3);
        assertThat(Stance.WAIT.wage(3)).isEqualTo(3);
    }

    @Test
    void pay_day_asks_each_member_the_wage_of_their_stance() {
        var retinue = Retinue.NONE.hire(MILITIA, 2, 4, 10);
        var party = Party.NONE.order("m0", Stance.STASHED);
        var settled = Payroll.settle(retinue, 11, 100, party::wage);
        assertThat(settled.paid()).isEqualTo(2 + 4);
        assertThat(party.dailyWages(retinue)).isEqualTo(6);
        // The plain pay day is unchanged: full wages.
        assertThat(Payroll.settle(retinue, 11, 100).paid()).isEqualTo(8);
    }

    @Test
    void a_party_forgets_who_left_the_retinue_but_keeps_its_prisoners() {
        var party = Party.NONE.order("m0", Stance.WAIT).order("m1", Stance.STASHED).gain("m1", 30).capture(LOOTER, 1, 5);
        var kept = party.keepOnly(List.of("m0"));
        assertThat(kept.stances()).containsOnlyKeys("m0");
        assertThat(kept.progress()).isEmpty();
        assertThat(kept.prisoners()).hasSize(1);
    }

    // --- Growth (companions) ---

    @Test
    void levels_ask_more_each_time() {
        assertThat(Growth.xpFor(1)).isZero();
        assertThat(Growth.xpFor(2)).isEqualTo(60);
        assertThat(Growth.xpFor(3)).isEqualTo(180);
        assertThat(Growth.xpFor(4)).isEqualTo(360);
        assertThat(Growth.levelOf(0)).isEqualTo(1);
        assertThat(Growth.levelOf(59)).isEqualTo(1);
        assertThat(Growth.levelOf(60)).isEqualTo(2);
        assertThat(Growth.levelOf(179)).isEqualTo(2);
        assertThat(Growth.levelOf(180)).isEqualTo(3);
        assertThat(Growth.levelOf(Long.MAX_VALUE / 4)).isEqualTo(Growth.MAX_LEVEL);
    }

    @Test
    void each_level_gained_gives_one_point() {
        var grown = Growth.gain(Progress.NEW, 200);
        assertThat(grown.level()).isEqualTo(3);
        assertThat(grown.points()).isEqualTo(2);
        assertThat(grown.xp()).isEqualTo(200);
        var more = Growth.gain(grown, 10);
        assertThat(more.points()).isEqualTo(2);
        assertThat(Growth.gain(grown, -5)).isEqualTo(grown);
    }

    @Test
    void a_point_raises_a_skill_by_one_up_to_the_most_a_companion_has() {
        var grown = Growth.gain(Progress.NEW, 60);
        var spent = Growth.spend(grown, osk(), Skill.COMBAT).orElseThrow();
        assertThat(spent.points()).isZero();
        assertThat(Growth.skill(osk(), spent, Skill.COMBAT)).isEqualTo(11);
        assertThat(Growth.skill(osk(), spent, Skill.TRADE)).isZero();
        assertThat(Growth.spend(spent, osk(), Skill.COMBAT)).isEmpty();
        var capped = new Progress(9999, 9, 1, Map.of(Skill.COMBAT, Companion.MAX_SKILL - 10));
        assertThat(Growth.spend(capped, osk(), Skill.COMBAT)).isEmpty();
        assertThat(Growth.spend(capped, osk(), Skill.RIDING)).isPresent();
    }

    @Test
    void a_companion_grows_a_little_stronger_with_level_and_combat() {
        assertThat(Growth.healthBonus(1)).isZero();
        assertThat(Growth.healthBonus(4)).isEqualTo(3);
        assertThat(Growth.attackPercent(0)).isZero();
        assertThat(Growth.attackPercent(10)).isEqualTo(20);
        assertThat(Growth.attackPercent(Companion.MAX_SKILL)).isEqualTo(40);
    }

    @Test
    void a_progress_refuses_nonsense() {
        assertThatThrownBy(() -> new Progress(-1, 1, 0, Map.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Progress(0, 0, 0, Map.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Progress(0, 1, -1, Map.of())).isInstanceOf(IllegalArgumentException.class);
    }

    // --- Days served ---

    @Test
    void every_day_served_with_a_body_teaches_and_the_stashed_learn_nothing() {
        var retinue = Retinue.NONE.hire(RECRUIT, 2, 1, 10);
        var party = Party.NONE.order("m1", Stance.STASHED).served(10);
        var later = party.serve(retinue, 12);
        assertThat(later.progress("m0").xp()).isEqualTo(20);
        assertThat(later.progress("m1").xp()).isZero();
        assertThat(later.servedUntil()).isEqualTo(12);
        // The same day again teaches nothing; days away count three at most.
        assertThat(later.serve(retinue, 12)).isEqualTo(later);
        assertThat(later.serve(retinue, 100).progress("m0").xp()).isEqualTo(20 + 30);
        // A party never served starts counting from today.
        assertThat(Party.NONE.serve(retinue, 50).progress("m0").xp()).isZero();
    }

    // --- Promotion (mercenaries) ---

    @Test
    void a_mercenary_with_the_experience_may_be_made_the_next_troop_for_emeralds() {
        var offers = Promotion.offers(tree(), MILITIA, 90, Terms.PLAIN);
        assertThat(offers).extracting(offer -> offer.to().id()).containsExactly(FOOTMAN, HUNTER);
        assertThat(offers).allMatch(Promotion.Offer::ready);
        // Tier 2 to 3: the hire price of a tier-3 soldier less a tier-2's, 12 - 6.
        assertThat(offers.getFirst().price()).isEqualTo(6);
        assertThat(offers.getFirst().wage()).isEqualTo(Terms.baseWage(3));
        assertThat(Promotion.offers(tree(), MILITIA, 89, Terms.PLAIN)).noneMatch(Promotion.Offer::ready);
        assertThat(Promotion.offers(tree(), FOOTMAN, 9999, Terms.PLAIN)).isEmpty();
        assertThat(Promotion.offers(tree(), LOOTER, 9999, Terms.PLAIN)).isEmpty();
    }

    @Test
    void trade_haggles_a_promotion_down_and_leadership_its_wage() {
        var offer = Promotion.offers(tree(), RECRUIT, 40, new Terms(30, 30, 4)).getFirst();
        // 6 - 3 = 3, 30% off, rounded up: 3.
        assertThat(offer.price()).isEqualTo(3);
        assertThat(Promotion.offers(tree(), MILITIA, 90, new Terms(30, 30, 4)).getFirst().price()).isEqualTo(5);
        assertThat(offer.wage()).isEqualTo(1);
    }

    @Test
    void a_promoted_mercenary_keeps_the_experience_left_over_and_takes_the_new_wage() {
        var retinue = Retinue.NONE.hire(MILITIA, 1, 1, 3);
        var party = Party.NONE.gain("m0", 100);
        var offer = Promotion.offers(tree(), MILITIA, party.progress("m0").xp(), Terms.PLAIN).getLast();
        var promoted = Promotion.promote(retinue, party, "m0", offer, tree().troop(MILITIA).orElseThrow());
        assertThat(promoted.retinue().member("m0").orElseThrow().troop()).isEqualTo(HUNTER);
        assertThat(promoted.retinue().member("m0").orElseThrow().wage()).isEqualTo(offer.wage());
        assertThat(promoted.party().progress("m0").xp()).isEqualTo(10);
        assertThat(promoted.retinue().member("m0").orElseThrow().since()).isEqualTo(3);
    }

    // --- Prisoners ---

    @Test
    void bandits_give_in_more_readily_broken_and_to_a_leader_never_always() {
        assertThat(Captivity.surrenderChance(0, false)).isEqualTo(35);
        assertThat(Captivity.surrenderChance(0, true)).isEqualTo(60);
        assertThat(Captivity.surrenderChance(10, false)).isEqualTo(55);
        assertThat(Captivity.surrenderChance(30, true)).isEqualTo(Captivity.MOST_SURRENDER);
        assertThat(Captivity.MOST_SURRENDER).isLessThan(100);
    }

    @Test
    void whether_one_gives_in_is_the_same_every_time_and_about_as_often_as_the_chance() {
        long seed = 1234;
        assertThat(Captivity.surrenders(seed, 77, 50)).isEqualTo(Captivity.surrenders(seed, 77, 50));
        long given = LongStream.range(0, 2000).filter(who -> Captivity.surrenders(seed, who, 35)).count();
        assertThat(given).isBetween(600L, 800L);
        assertThat(LongStream.range(0, 200).noneMatch(who -> Captivity.surrenders(seed, who, 0))).isTrue();
        assertThat(LongStream.range(0, 200).allMatch(who -> Captivity.surrenders(seed, who, 100))).isTrue();
    }

    @Test
    void only_a_badly_hurt_bandit_gives_in() {
        assertThat(Captivity.beaten(6, 20)).isTrue();
        assertThat(Captivity.beaten(7, 20)).isFalse();
        assertThat(Captivity.beaten(0, 20)).isFalse();
    }

    @Test
    void leadership_keeps_more_prisoners() {
        assertThat(Captivity.cap(0)).isEqualTo(3);
        assertThat(Captivity.cap(10)).isEqualTo(8);
    }

    @Test
    void a_prisoner_is_worth_more_the_better_and_trade_sells_dearer() {
        assertThat(IntStream.rangeClosed(1, 6).map(tier -> Captivity.ransom(tier, 0)).toArray()).containsExactly(4, 9, 16, 25, 36, 50);
        assertThat(Captivity.ransom(2, 10)).isEqualTo(9);
        assertThat(Captivity.ransom(4, 10)).isEqualTo(27);
        assertThat(Captivity.ransom(6, 99)).isEqualTo(65);
    }

    @Test
    void a_prisoner_is_won_over_by_leadership_and_by_time() {
        assertThat(Captivity.recruitChance(0, 0)).isEqualTo(10);
        assertThat(Captivity.recruitChance(5, 2)).isEqualTo(35);
        assertThat(Captivity.recruitChance(30, 30)).isEqualTo(Captivity.MOST_RECRUIT);
        long seed = 99;
        assertThat(Captivity.recruits(seed, "p1", 7, 40)).isEqualTo(Captivity.recruits(seed, "p1", 7, 40));
        long won = LongStream.range(0, 1000).filter(day -> Captivity.recruits(seed, "p1", day, 40)).count();
        assertThat(won).isBetween(320L, 480L);
    }

    @Test
    void prisoners_are_taken_numbered_released_and_asked_once_a_day() {
        var party = Party.NONE.capture(LOOTER, 1, 5).capture(LOOTER, 1, 6);
        assertThat(party.prisoners()).extracting(Prisoner::id).containsExactly("p0", "p1");
        assertThat(party.prisoner("p1").orElseThrow().daysHeld(9)).isEqualTo(3);
        var asked = party.tried("p0", 8);
        assertThat(asked.prisoner("p0").orElseThrow().mayBeAsked(8)).isFalse();
        assertThat(asked.prisoner("p0").orElseThrow().mayBeAsked(9)).isTrue();
        var freed = asked.release("p0");
        assertThat(freed.prisoners()).extracting(Prisoner::id).containsExactly("p1");
        // Numbers are never given twice.
        assertThat(freed.capture(LOOTER, 1, 9).prisoners()).extracting(Prisoner::id).containsExactly("p1", "p2");
    }

    @Test
    void a_prisoner_refuses_nonsense() {
        assertThatThrownBy(() -> new Prisoner("p0", LOOTER, 0, 1, Prisoner.NEVER)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Party.NONE.capture(LOOTER, 1, 1).capture(LOOTER, 1, 1).withPrisoners(
                List.of(new Prisoner("p0", LOOTER, 1, 1, Prisoner.NEVER), new Prisoner("p0", LOOTER, 1, 1, Prisoner.NEVER))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
