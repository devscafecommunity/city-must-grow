package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.QuestFixtures.DAY;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.OTHER_PLAYER;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.PLAYER;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.names;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class QuestLogTest {

    private final QuestContext context = village(30);
    private final RivalsSource rivals = new RivalsSource();
    private final List<QuestOffer> offers = rivals.offers(context, SimRandom.seeded(3));
    private final Function<Quest, QuestPlan> plans = quest -> rivals.plan(quest.offer(), names(context.people()));
    private final QuestLog log = new QuestLog();

    private QuestOffer quarrel(String twist) {
        return offers.stream().filter(offer -> offer.twist().equals(twist)).findFirst().orElseThrow();
    }

    @Test
    void a_mission_is_settled_with_the_giver_once_everyone_was_heard() {
        var offer = quarrel("rival_lies");
        var quest = log.accept(PLAYER, offer, DAY, RivalsSource.DAYS);
        var rival = offer.roles().get("rival");
        var witness = offer.roles().get("witness");

        assertThat(log.choose(PLAYER, quest.id(), "side_giver", offer.giver(), plans.apply(quest), DAY)).as("not heard yet").isEmpty();
        assertThat(log.waiting(PLAYER, rival, plans)).hasSize(1);
        assertThat(log.talk(PLAYER, quest.id(), witness, plans)).isPresent();
        assertThat(log.talk(PLAYER, quest.id(), witness, plans)).as("asked once").isEmpty();
        assertThat(log.talk(OTHER_PLAYER, quest.id(), rival, plans)).as("another's mission").isEmpty();
        var heard = log.talk(PLAYER, quest.id(), rival, plans).orElseThrow();
        assertThat(heard.step().said().key()).isEqualTo("citymustgrow.quest.rivals.said.rival.rival_lies");
        assertThat(log.choose(PLAYER, quest.id(), "side_giver", rival, plans.apply(quest), DAY)).as("only with the giver").isEmpty();
        assertThat(log.choose(PLAYER, quest.id(), "no_such", offer.giver(), plans.apply(quest), DAY)).isEmpty();

        var settled = log.choose(PLAYER, quest.id(), "side_giver", offer.giver(), plans.apply(quest), DAY).orElseThrow();

        assertThat(settled.quest().state()).isEqualTo(Quest.State.DONE);
        assertThat(settled.quest().outcome()).isEqualTo("side_giver");
        assertThat(log.open(offer.origin(), DAY + QuestLog.REST_DAYS - 1)).as("the quarrel rests").isFalse();
        assertThat(log.open(offer.origin(), DAY + QuestLog.REST_DAYS)).isTrue();
    }

    @Test
    void a_reconciled_quarrel_never_gives_a_mission_again() {
        var offer = quarrel("giver_lies");
        var quest = log.accept(PLAYER, offer, DAY, RivalsSource.DAYS);
        offer.roles().values().forEach(person -> log.talk(PLAYER, quest.id(), person, plans));

        log.choose(PLAYER, quest.id(), "reconcile", offer.giver(), plans.apply(quest), DAY).orElseThrow();

        assertThat(log.open(offer.origin(), Long.MAX_VALUE - 1)).isFalse();
        log.lapse(DAY + 100, any -> true);
        assertThat(log.open(offer.origin(), DAY + 100)).as("settled for good survives the sweep").isFalse();
    }

    @Test
    void one_mission_a_problem_and_a_handful_a_player() {
        var offer = offers.getFirst();
        log.accept(PLAYER, offer, DAY, 3);
        assertThat(log.refusal(OTHER_PLAYER, offer, DAY)).contains(QuestLog.Refusal.TAKEN);
        offers.stream().skip(1).limit(QuestLog.MOST_ACTIVE - 1).forEach(each -> log.accept(PLAYER, each, DAY, 3));
        assertThat(log.refusal(PLAYER, offers.get(QuestLog.MOST_ACTIVE), DAY)).contains(QuestLog.Refusal.TOO_MANY);
        assertThat(log.refusal(OTHER_PLAYER, offers.get(QuestLog.MOST_ACTIVE), DAY)).isEmpty();
    }

    @Test
    void a_mission_fails_past_its_days_when_impossible_or_given_up_and_its_problem_rests() {
        var late = log.accept(PLAYER, offers.get(0), DAY, 2);
        var impossible = log.accept(PLAYER, offers.get(1), DAY, 5);
        var givenUp = log.accept(PLAYER, offers.get(2), DAY, 5);
        var fine = log.accept(PLAYER, offers.get(3), DAY, 5);

        assertThat(log.abandon(OTHER_PLAYER, givenUp.id(), DAY)).isEmpty();
        assertThat(log.abandon(PLAYER, givenUp.id(), DAY)).get().extracting(Quest::state).isEqualTo(Quest.State.FAILED);
        var failed = log.lapse(DAY + 3, quest -> quest.id() != impossible.id());

        assertThat(failed).extracting(Quest::id).containsExactlyInAnyOrder(late.id(), impossible.id());
        assertThat(log.active(PLAYER)).extracting(Quest::id).containsExactly(fine.id());
        assertThat(log.open(offers.get(0).origin(), DAY + 3)).isFalse();
        assertThat(log.of(PLAYER)).as("kept for the journal").hasSize(4);
        log.lapse(DAY + 3 + QuestLog.KEPT_DAYS + 5, quest -> true);
        assertThat(log.of(PLAYER)).as("forgotten at last, the late one failed too").isEmpty();
    }

    @Test
    void the_log_is_saved_and_restored_as_it_was() {
        var quest = log.accept(PLAYER, offers.getFirst(), DAY, 5);
        log.talk(PLAYER, quest.id(), offers.getFirst().roles().get("witness"), plans);
        log.abandon(PLAYER, log.accept(PLAYER, offers.get(1), DAY, 5).id(), DAY);

        var restored = QuestLog.restore(log.state());

        assertThat(restored.state()).isEqualTo(log.state());
        assertThat(restored.accept(PLAYER, offers.get(2), DAY, 5).id()).as("ids go on").isEqualTo(3);
    }
}
