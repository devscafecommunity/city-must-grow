package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.QuestFixtures.DAY;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.PLAYER;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.names;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.quest.QuestTargets.Kind;
import com.devscafe.citymustgrow.core.quest.QuestTargets.Target;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class QuestTargetsTest {

    private final QuestContext context = village(30);
    private final RivalsSource rivals = new RivalsSource();
    private final RumourSource rumour = new RumourSource();
    private final QuestLog log = new QuestLog();

    private QuestPlan plan(QuestSource source, Quest quest) {
        return source.plan(quest.offer(), names(context.people()));
    }

    private Quest taken(QuestSource source, Function<QuestOffer, Boolean> which) {
        var offer = source.offers(context, SimRandom.seeded(3)).stream().filter(which::apply).findFirst().orElseThrow();
        return log.accept(PLAYER, offer, DAY, 5);
    }

    @Test
    void a_fresh_mission_points_at_everyone_still_to_be_heard_required_first() {
        var quest = taken(rumour, offer -> true);
        var plan = plan(rumour, quest);

        var targets = QuestTargets.next(quest, plan);

        var required = plan.steps().stream().filter(QuestPlan.Step::required).map(step -> new Target(step.role(), Kind.TALK)).toList();
        var optional = plan.steps().stream().filter(step -> !step.required()).map(step -> new Target(step.role(), Kind.TALK)).toList();
        assertThat(optional).as("the rumour has vouchers to ask, if one likes").isNotEmpty();
        assertThat(targets).startsWith(required.toArray(Target[]::new));
        assertThat(targets.subList(required.size(), targets.size())).containsExactlyElementsOf(optional);
    }

    @Test
    void a_step_done_is_no_longer_a_place_to_go() {
        var quest = taken(rivals, offer -> offer.twist().equals("rival_lies"));
        var rival = quest.roles().get("rival");
        var heard = log.talk(PLAYER, quest.id(), rival, q -> plan(rivals, q)).orElseThrow().quest();

        assertThat(QuestTargets.next(heard, plan(rivals, heard))).containsExactly(new Target("witness", Kind.TALK));
    }

    @Test
    void once_ripe_the_giver_is_where_to_go_to_settle_it() {
        var quest = taken(rivals, offer -> offer.twist().equals("rival_lies"));
        var now = quest;
        for (var person : List.of(quest.roles().get("rival"), quest.roles().get("witness"))) {
            now = log.talk(PLAYER, quest.id(), person, q -> plan(rivals, q)).orElseThrow().quest();
        }

        assertThat(QuestTargets.next(now, plan(rivals, now))).containsExactly(new Target(QuestOffer.GIVER, Kind.SETTLE));
    }

    @Test
    void a_ripe_mission_with_optional_steps_left_settles_first_then_the_rest() {
        var quest = taken(rumour, offer -> true);
        var plan = plan(rumour, quest);
        var now = quest;
        for (var step : plan.steps().stream().filter(QuestPlan.Step::required).toList()) {
            now = log.talk(PLAYER, quest.id(), quest.roles().get(step.role()), q -> plan(rumour, q)).orElseThrow().quest();
        }

        var targets = QuestTargets.next(now, plan);

        assertThat(targets.getFirst()).isEqualTo(new Target(QuestOffer.GIVER, Kind.SETTLE));
        assertThat(targets.subList(1, targets.size())).allMatch(target -> target.kind() == Kind.TALK && target.role().startsWith("voucher"));
    }

    @Test
    void a_finished_mission_points_nowhere() {
        var quest = taken(rivals, offer -> true);
        var given = log.abandon(PLAYER, quest.id(), DAY).orElseThrow();

        assertThat(QuestTargets.next(given, plan(rivals, given))).isEmpty();
    }

    @Test
    void the_first_target_is_the_one_a_march_heads_for() {
        var quest = taken(rivals, offer -> offer.twist().equals("instigator"));
        var plan = plan(rivals, quest);

        assertThat(QuestTargets.first(quest, plan)).contains(QuestTargets.next(quest, plan).getFirst());
        assertThat(QuestTargets.first(log.abandon(PLAYER, quest.id(), DAY).orElseThrow(), plan)).isEmpty();
    }
}
