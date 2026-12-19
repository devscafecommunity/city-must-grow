package com.devscafe.citymustgrow.core.progression;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class SheetTest {

    private final PerkTree tree = PerkTree.DEFAULT;

    /** A sheet with {@code skill} at exactly {@code level}. */
    private Sheet at(Sheet sheet, Skill skill, int level) {
        long missing = XpCurve.threshold(level) - sheet.xp(skill);
        var practice = java.util.Arrays.stream(Practice.values()).filter(each -> each.skill() == skill
                && each.hundredths() % 100 == 0).findFirst().orElseThrow();
        long units = Math.ceilDiv(missing * 100, practice.hundredths());
        return sheet.practise(tree, practice, units).sheet();
    }

    @Test
    void a_new_sheet_knows_nothing_and_stands_at_main_level_one() {
        var sheet = Sheet.NEW;
        for (var skill : Skill.values()) {
            assertThat(sheet.level(skill)).isZero();
            assertThat(sheet.points(tree, skill)).isZero();
        }
        assertThat(sheet.mainLevel()).isEqualTo(1);
        assertThat(sheet.modifier(tree, Effect.MELEE_DAMAGE)).isZero();
    }

    @Test
    void practice_raises_its_own_skill_by_its_rate_and_says_which_rose() {
        var practised = Sheet.NEW.practise(tree, Practice.MELEE_HIT, 200);
        assertThat(practised.sheet().xp(Skill.COMBAT)).isEqualTo(200);
        assertThat(practised.sheet().level(Skill.COMBAT)).isEqualTo(1);
        assertThat(practised.raised()).containsExactly(Skill.COMBAT);
        assertThat(practised.sheet().xp(Skill.TRADE)).isZero();
        assertThat(practised.sheet().tally(Practice.MELEE_HIT)).isEqualTo(200);
        var again = practised.sheet().practise(tree, Practice.MELEE_HIT, 10);
        assertThat(again.raised()).isEmpty();
    }

    @Test
    void fractions_of_experience_add_up_across_practice() {
        // Riding: one XP per four blocks.
        var sheet = Sheet.NEW;
        for (int i = 0; i < 8; i++) {
            sheet = sheet.practise(tree, Practice.RIDDEN_BLOCK, 1).sheet();
        }
        assertThat(sheet.xp(Skill.RIDING)).isEqualTo(2);
        assertThat(sheet.tally(Practice.RIDDEN_BLOCK)).isEqualTo(8);
    }

    @Test
    void nothing_is_practised_by_nothing() {
        var practised = Sheet.NEW.practise(tree, Practice.TRADED_EMERALD, 0);
        assertThat(practised.sheet()).isEqualTo(Sheet.NEW);
        assertThat(Sheet.NEW.practise(tree, Practice.TRADED_EMERALD, -5).sheet()).isEqualTo(Sheet.NEW);
    }

    @Test
    void the_main_level_rises_with_every_four_skill_levels() {
        var sheet = at(Sheet.NEW, Skill.COMBAT, 3);
        assertThat(sheet.mainLevel()).isEqualTo(1);
        sheet = at(sheet, Skill.TRADE, 1);
        assertThat(sheet.mainLevel()).isEqualTo(2);
        sheet = at(sheet, Skill.SPEECH, 4);
        assertThat(sheet.mainLevel()).isEqualTo(3);
    }

    @Test
    void each_tier_reached_gives_a_point_for_that_skill_only() {
        var sheet = at(Sheet.NEW, Skill.COMBAT, 2);
        assertThat(sheet.points(tree, Skill.COMBAT)).isEqualTo(1);
        assertThat(sheet.points(tree, Skill.TRADE)).isZero();
        sheet = at(sheet, Skill.COMBAT, 5);
        assertThat(sheet.points(tree, Skill.COMBAT)).isEqualTo(2);
        assertThat(sheet.points(tree)).isEqualTo(2);
    }

    @Test
    void the_masters_point_waits_for_main_level_six() {
        var ten = at(Sheet.NEW, Skill.COMBAT, 10).take(tree, "strong_arm").sheet().take(tree, "thick_skin").sheet();
        assertThat(ten.mainLevel()).isLessThan(6);
        assertThat(ten.points(tree, Skill.COMBAT)).isZero();
        var wide = at(at(ten, Skill.TRADE, 5), Skill.SPEECH, 5);
        assertThat(wide.points(tree, Skill.COMBAT)).isEqualTo(1);
    }

    @Test
    void a_perk_is_taken_once_its_tier_is_reached_and_spends_the_point() {
        var sheet = at(Sheet.NEW, Skill.COMBAT, 2);
        assertThat(sheet.verdict(tree, "strong_arm")).isEqualTo(Sheet.Verdict.OK);
        var taken = sheet.take(tree, "strong_arm");
        assertThat(taken.verdict()).isEqualTo(Sheet.Verdict.OK);
        assertThat(taken.sheet().perks()).containsExactly("strong_arm");
        assertThat(taken.sheet().points(tree, Skill.COMBAT)).isZero();
        assertThat(taken.sheet().modifier(tree, Effect.MELEE_DAMAGE)).isEqualTo(10);
    }

    @Test
    void the_server_refuses_every_perk_the_rules_do_not_allow() {
        var fresh = Sheet.NEW;
        assertThat(fresh.verdict(tree, "no_such_perk")).isEqualTo(Sheet.Verdict.UNKNOWN);
        assertThat(fresh.verdict(tree, "strong_arm")).isEqualTo(Sheet.Verdict.SKILL_TOO_LOW);
        var two = at(fresh, Skill.COMBAT, 2).take(tree, "strong_arm").sheet();
        assertThat(two.verdict(tree, "strong_arm")).isEqualTo(Sheet.Verdict.TAKEN);
        // Its pair: one or the other, never both (Bannerlord).
        assertThat(two.verdict(tree, "quick_hand")).isEqualTo(Sheet.Verdict.PAIR_TAKEN);
        // The master's perk asks for skill level 10 and main level 6.
        var ten = at(two, Skill.COMBAT, 10);
        assertThat(ten.mainLevel()).isLessThan(6);
        assertThat(ten.verdict(tree, "veteran")).isEqualTo(Sheet.Verdict.MAIN_TOO_LOW);
        var refused = ten.take(tree, "veteran");
        assertThat(refused.verdict()).isEqualTo(Sheet.Verdict.MAIN_TOO_LOW);
        assertThat(refused.sheet()).isEqualTo(ten);
        var wide = at(at(ten, Skill.TRADE, 5), Skill.SPEECH, 5);
        assertThat(wide.mainLevel()).isGreaterThanOrEqualTo(6);
        assertThat(wide.verdict(tree, "veteran")).isEqualTo(Sheet.Verdict.OK);
    }

    @Test
    void modifiers_of_every_perk_taken_add_up_per_effect() {
        var sheet = at(Sheet.NEW, Skill.COMBAT, 5);
        sheet = sheet.take(tree, "strong_arm").sheet().take(tree, "true_strike").sheet();
        assertThat(sheet.modifier(tree, Effect.MELEE_DAMAGE)).isEqualTo(25);
        assertThat(sheet.modifier(tree, Effect.MAX_HEALTH)).isZero();
        sheet = at(sheet, Skill.ENGINEERING, 5).take(tree, "stonehand").sheet();
        assertThat(sheet.modifier(tree, Effect.MELEE_DAMAGE)).isEqualTo(30);
        assertThat(sheet.modifier(tree, Effect.WORK_SPEED)).isEqualTo(10);
    }

    @Test
    void an_apprentice_perk_quickens_only_its_own_skill() {
        var sheet = at(Sheet.NEW, Skill.TRADE, 2).take(tree, "eye_for_business").sheet();
        long before = sheet.xp(Skill.TRADE);
        var after = sheet.practise(tree, Practice.TRADED_EMERALD, 100).sheet();
        // 2 XP an emerald, +25%.
        assertThat(after.xp(Skill.TRADE) - before).isEqualTo(250);
        long combat = after.practise(tree, Practice.MELEE_HIT, 100).sheet().xp(Skill.COMBAT);
        assertThat(combat).isEqualTo(100);
    }

    @Test
    void a_sheet_is_rebuilt_from_what_was_saved() {
        var sheet = at(Sheet.NEW, Skill.COMBAT, 2).take(tree, "quick_hand").sheet()
                .practise(tree, Practice.RIDDEN_BLOCK, 3).sheet();
        var restored = new Sheet(sheet.centiXp(), sheet.perks(), sheet.tallies());
        assertThat(restored).isEqualTo(sheet);
        assertThat(restored.perks()).isEqualTo(List.of("quick_hand"));
    }
}
