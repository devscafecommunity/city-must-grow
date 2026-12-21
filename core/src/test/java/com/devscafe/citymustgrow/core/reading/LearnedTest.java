package com.devscafe.citymustgrow.core.reading;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LearnedTest {

    private static final PerkTree TREE = PerkTree.DEFAULT;

    private static Sheet haggler() {
        var sheet = new Sheet(Map.of(Skill.TRADE, XpCurve.threshold(2) * 100), List.of(), Map.of());
        return sheet.take(TREE, "haggler").sheet();
    }

    @Test
    void the_perks_of_books_count_in_every_effect_beside_the_sheets() {
        var sheet = haggler();
        assertThat(Learned.withPerks(sheet, List.of("eye_for_business")).modifier(TREE, Effect.PRICE)).isEqualTo(150);
        assertThat(Learned.withPerks(sheet, List.of("eye_for_business")).modifier(TREE, Effect.XP_GAIN)).isEqualTo(25);
        assertThat(Learned.withPerks(sheet, List.of()).modifier(TREE, Effect.XP_GAIN)).isZero();
    }

    @Test
    void practice_is_quickened_by_a_books_apprentice_perk_and_the_sheet_keeps_only_its_own_perks() {
        var practised = Learned.practise(haggler(), List.of("eye_for_business"), TREE, Practice.TRADED_EMERALD, 100);
        // Two XP an emerald, +25% by the book's Eye for Business.
        assertThat(practised.sheet().xp(Skill.TRADE)).isEqualTo(XpCurve.threshold(2) + 250);
        assertThat(practised.sheet().perks()).containsExactly("haggler");
        assertThat(practised.sheet().tally(Practice.TRADED_EMERALD)).isEqualTo(100);
        var plain = Learned.practise(haggler(), List.of(), TREE, Practice.TRADED_EMERALD, 100);
        assertThat(plain.sheet().xp(Skill.TRADE)).isEqualTo(XpCurve.threshold(2) + 200);
    }

    @Test
    void a_books_perk_the_sheet_already_holds_is_not_counted_twice() {
        var sheet = haggler();
        assertThat(Learned.withPerks(sheet, List.of("haggler")).modifier(TREE, Effect.PRICE)).isEqualTo(150);
    }

    @Test
    void a_books_perk_does_not_spend_the_sheets_points() {
        var sheet = haggler();
        assertThat(sheet.points(TREE, Skill.TRADE)).isZero();
        var practised = Learned.practise(sheet, List.of("eye_for_business"), TREE, Practice.TRADED_EMERALD,
                (XpCurve.threshold(5) - XpCurve.threshold(2)) / 2);
        assertThat(practised.sheet().points(TREE, Skill.TRADE)).isEqualTo(1);
    }
}
