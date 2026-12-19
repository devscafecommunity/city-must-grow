package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.QuestFixtures.names;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Conduct;
import java.util.List;
import org.junit.jupiter.api.Test;

class RivalsSourceTest {

    private final RivalsSource source = new RivalsSource();
    private final QuestContext context = village(30);
    private final List<QuestOffer> offers = source.offers(context, SimRandom.seeded(5));

    @Test
    void every_quarrel_is_between_two_rivals_with_a_witness_of_neither() {
        assertThat(offers).as("thirty people have rivals among them").hasSizeGreaterThan(3);
        assertThat(offers).allSatisfy(offer -> {
            var giver = offer.giver();
            var rival = offer.roles().get(RivalsSource.RIVAL);
            var witness = offer.roles().get(RivalsSource.WITNESS);
            assertThat(Bond.between(giver, rival)).isEqualTo(Bond.RIVALS);
            assertThat(witness).isNotIn(giver, rival);
            assertThat(offer.origin()).startsWith("rivals:");
        });
        assertThat(offers.stream().map(QuestOffer::origin).distinct().count()).as("one per pair").isEqualTo(offers.size());
        assertThat(source.offers(context, SimRandom.seeded(5))).as("the same village gives the same").isEqualTo(offers);
    }

    @Test
    void the_one_who_stirs_is_a_rival_of_either_and_is_confronted_and_may_be_exposed() {
        var stirred = offers.stream().filter(offer -> offer.twist().equals("instigator")).findFirst().orElseThrow();
        var instigator = stirred.roles().get(RivalsSource.INSTIGATOR);
        assertThat(List.of(Bond.between(instigator, stirred.giver()), Bond.between(instigator,
                stirred.roles().get(RivalsSource.RIVAL)))).contains(Bond.RIVALS);
        var plan = source.plan(stirred, names(context.people()));
        assertThat(plan.steps()).extracting(QuestPlan.Step::role).containsExactly("rival", "witness", "instigator");
        assertThat(plan.choices()).extracting(QuestPlan.Choice::key).containsExactly("side_giver", "side_rival", "reconcile", "expose");
        assertThat(effects(plan, "side_giver")).contains(new Effect.Shown(Conduct.Event.TAKEN_IN));
        assertThat(effects(plan, "expose")).contains(new Effect.Relation(RivalsSource.INSTIGATOR, RivalsSource.EXPOSED),
                new Effect.Settled());
    }

    @Test
    void siding_with_the_liar_is_judged_falsely_and_with_the_other_fairly() {
        var giverLies = offers.stream().filter(offer -> offer.twist().equals("giver_lies")).findFirst().orElseThrow();
        var plan = source.plan(giverLies, names(context.people()));
        assertThat(plan.choices()).extracting(QuestPlan.Choice::key).doesNotContain("expose");
        assertThat(plan.steps()).allMatch(QuestPlan.Step::required).hasSize(2);
        assertThat(effects(plan, "side_giver")).contains(new Effect.Shown(Conduct.Event.JUDGED_FALSELY),
                new Effect.Relation("giver", RivalsSource.SIDED), new Effect.Relation("rival", -RivalsSource.SIDED));
        assertThat(effects(plan, "side_rival")).contains(new Effect.Shown(Conduct.Event.JUDGED_FAIRLY));
        assertThat(effects(plan, "reconcile")).contains(new Effect.Settled());
        assertThat(plan.steps().get(1).said().key()).isEqualTo("citymustgrow.quest.rivals.said.witness.giver_lies");
    }

    @Test
    void a_village_with_no_one_else_to_witness_gives_no_quarrel() {
        var two = new QuestContext(QuestFixtures.VILLAGE, offers.isEmpty() ? List.of() : List.of(
                context.find(offers.getFirst().giver()).orElseThrow(),
                context.find(offers.getFirst().roles().get("rival")).orElseThrow()), QuestFixtures.DAY);
        assertThat(source.offers(two, SimRandom.seeded(5))).isEmpty();
    }

    static List<Effect> effects(QuestPlan plan, String key) {
        return plan.choices().stream().filter(choice -> choice.key().equals(key)).findFirst().orElseThrow().effects();
    }
}
