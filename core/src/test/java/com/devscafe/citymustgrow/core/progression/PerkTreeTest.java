package com.devscafe.citymustgrow.core.progression;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PerkTreeTest {

    private final PerkTree tree = PerkTree.DEFAULT;

    @Test
    void every_skill_has_two_pairs_and_a_masters_perk() {
        for (var skill : Skill.values()) {
            assertThat(tree.of(skill, 0)).as(skill + " tier 1").hasSize(2);
            assertThat(tree.of(skill, 1)).as(skill + " tier 2").hasSize(2);
            assertThat(tree.of(skill, 2)).as(skill + " master").hasSize(1);
        }
        assertThat(tree.perks()).hasSize(35);
    }

    @Test
    void the_tiers_open_at_skill_levels_two_five_and_ten_the_last_with_main_level_six() {
        assertThat(PerkTree.TIERS).extracting(PerkTree.Tier::skillLevel).containsExactly(2, 5, 10);
        assertThat(PerkTree.TIERS).extracting(PerkTree.Tier::mainLevel).containsExactly(0, 0, 6);
    }

    @Test
    void ids_are_unique_and_every_perk_does_something() {
        assertThat(tree.perks().stream().map(Perk::id).collect(Collectors.toSet())).hasSize(tree.perks().size());
        assertThat(tree.perks()).allSatisfy(perk -> {
            assertThat(perk.modifiers()).isNotEmpty();
            assertThat(perk.modifiers()).allSatisfy(modifier -> assertThat(modifier.value()).isPositive());
        });
    }

    @Test
    void the_examples_the_player_accepted_are_there() {
        // Leadership: more troops; Trade: better prices; Engineering: faster works; Riding: faster on horseback.
        assertThat(sum(Skill.LEADERSHIP, Effect.GUARD_CAP)).isPositive();
        assertThat(sum(Skill.TRADE, Effect.PRICE)).isPositive();
        assertThat(sum(Skill.ENGINEERING, Effect.WORK_SPEED)).isPositive();
        assertThat(sum(Skill.RIDING, Effect.MOUNT_SPEED)).isPositive();
    }

    @Test
    void trade_perks_alone_reach_but_never_pass_the_markets_bonus_cap() {
        // The market's cap (MarketTerms.DEFAULT, 300 basis points) keeps buying and selling back a loss.
        int best = tree.of(Skill.TRADE, 0).stream().mapToInt(perk -> perk.value(Effect.PRICE)).max().orElse(0)
                + tree.of(Skill.TRADE, 1).stream().mapToInt(perk -> perk.value(Effect.PRICE)).max().orElse(0)
                + tree.of(Skill.TRADE, 2).stream().mapToInt(perk -> perk.value(Effect.PRICE)).max().orElse(0);
        assertThat(best).isEqualTo(300);
    }

    @Test
    void a_perk_is_found_by_its_id() {
        assertThat(tree.find("warlord")).hasValueSatisfying(perk -> {
            assertThat(perk.skill()).isEqualTo(Skill.LEADERSHIP);
            assertThat(perk.tier()).isEqualTo(2);
            assertThat(perk.value(Effect.GUARD_CAP)).isEqualTo(2);
        });
        assertThat(tree.find("nobody")).isEmpty();
    }

    private int sum(Skill skill, Effect effect) {
        return tree.of(skill).stream().mapToInt(perk -> perk.value(effect)).sum();
    }
}
