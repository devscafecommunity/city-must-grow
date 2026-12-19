package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.QuestFixtures.names;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Temper;
import java.util.List;
import org.junit.jupiter.api.Test;

class RumourSourceTest {

    private final RumourSource source = new RumourSource();
    private final QuestContext context = village(30);
    private final List<QuestOffer> offers = source.offers(context, SimRandom.seeded(9));

    @Test
    void the_suspects_are_the_givers_rivals_and_the_chatty_each_with_someone_else_to_vouch() {
        assertThat(offers).isNotEmpty();
        assertThat(offers).allSatisfy(offer -> {
            var suspects = suspects(offer);
            assertThat(suspects).hasSizeBetween(2, RumourSource.MOST_SUSPECTS).doesNotContain(offer.giver());
            assertThat(suspects).allMatch(suspect -> Bond.between(suspect, offer.giver()) == Bond.RIVALS
                    || Temper.of(suspect) == Temper.CHATTY);
            var vouchers = java.util.stream.IntStream.range(0, suspects.size())
                    .mapToObj(i -> offer.roles().get(RumourSource.VOUCHER + i)).toList();
            assertThat(vouchers).doesNotHaveDuplicates().doesNotContainAnyElementsOf(suspects).doesNotContain(offer.giver());
            assertThat(offer.roles().get(RumourSource.CULPRIT)).isEqualTo(suspects.get(Integer.parseInt(offer.twist())));
        });
    }

    @Test
    void only_the_culprits_voucher_gives_them_away_and_accusing_them_is_fair() {
        var offer = offers.getFirst();
        int culprit = Integer.parseInt(offer.twist());
        var plan = source.plan(offer, names(context.people()));
        for (int i = 0; i < suspects(offer).size(); i++) {
            var voucher = plan.steps().get(2 * i + 1);
            assertThat(voucher.required()).as("checking a story is up to the player").isFalse();
            assertThat(voucher.said().key()).endsWith(i == culprit ? ".false" : ".true");
            assertThat(plan.steps().get(2 * i).required()).isTrue();
            var accused = RivalsSourceTest.effects(plan, "accuse_" + i);
            assertThat(accused).contains(new Effect.Shown(i == culprit ? Conduct.Event.JUDGED_FAIRLY : Conduct.Event.ACCUSED_WRONGLY));
        }
        assertThat(RivalsSourceTest.effects(plan, "let_go")).contains(new Effect.Shown(Conduct.Event.SPARED));
    }

    private static List<com.devscafe.citymustgrow.core.village.InhabitantId> suspects(QuestOffer offer) {
        return java.util.stream.IntStream.iterate(0, i -> offer.roles().containsKey(RumourSource.SUSPECT + i), i -> i + 1)
                .mapToObj(i -> offer.roles().get(RumourSource.SUSPECT + i)).toList();
    }
}
