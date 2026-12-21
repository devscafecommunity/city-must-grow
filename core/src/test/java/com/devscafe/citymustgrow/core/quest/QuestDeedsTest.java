package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.ErrandsTest.CENTER;
import static com.devscafe.citymustgrow.core.quest.ErrandsTest.SITE;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.DAY;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.OTHER_PLAYER;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.PLAYER;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** The deeds out in the world that move errands on (decision missoes §11). */
class QuestDeedsTest {

    private final QuestLog log = new QuestLog();

    private Quest take(Errand errand, List<Lead> leads) {
        var offer = ErrandsTest.offer(errand, leads);
        return log.accept(PLAYER, offer, DAY, 5);
    }

    private Function<Quest, QuestPlan> plans(Errand errand) {
        return quest -> ErrandsTest.plan(errand, quest.offer());
    }

    private static Deed.Slain slain(String kind, Position at) {
        return new Deed.Slain(Set.of(kind, "minecraft:zombie"), at);
    }

    @Test
    void foes_killed_near_the_village_count_up_to_what_the_hunt_needs_and_then_it_is_ripe() {
        var hunt = new HuntErrand();
        var quest = take(hunt, List.of(new Lead.Sighted(9)));
        var near = new Position(CENTER.x() + 90, 60, CENTER.z());
        var far = new Position(CENTER.x() + 97, 60, CENTER.z());

        assertThat(log.advance(PLAYER, slain(Objective.Slay.MONSTER, far), plans(hunt))).as("beyond the radius").isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Slain(Set.of("minecraft:cow"), near), plans(hunt))).as("not a monster").isEmpty();
        assertThat(log.advance(OTHER_PLAYER, slain(Objective.Slay.MONSTER, near), plans(hunt))).as("another's kill").isEmpty();
        for (int i = 1; i < HuntErrand.COUNT; i++) {
            var moved = log.advance(PLAYER, slain(Objective.Slay.MONSTER, near), plans(hunt));
            assertThat(moved).singleElement().satisfies(step -> assertThat(step.finished()).isFalse());
        }
        assertThat(log.find(quest.id()).orElseThrow().tally(0)).isEqualTo(HuntErrand.COUNT - 1);
        assertThat(QuestLog.ripe(log.find(quest.id()).orElseThrow(), plans(hunt).apply(quest))).isFalse();

        var last = log.advance(PLAYER, slain(Objective.Slay.MONSTER, near), plans(hunt));

        assertThat(last).singleElement().satisfies(step -> assertThat(step.finished()).isTrue());
        var now = log.find(quest.id()).orElseThrow();
        assertThat(now.done(0)).isTrue();
        assertThat(QuestLog.ripe(now, plans(hunt).apply(now))).isTrue();
        assertThat(log.advance(PLAYER, slain(Objective.Slay.MONSTER, near), plans(hunt))).as("done is done").isEmpty();
    }

    @Test
    void a_hideout_counts_cleared_only_on_its_own_site() {
        var bounty = new HideoutErrand();
        var quest = take(bounty, List.of(new Lead.Hideout(SITE, 500)));

        assertThat(log.advance(PLAYER, new Deed.Cleared(new Position(SITE.x() + 1, SITE.y(), SITE.z())), plans(bounty))).isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Arrived(SITE, Set.of()), plans(bounty))).as("standing there clears nothing").isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Cleared(new Position(SITE.x(), 0, SITE.z())), plans(bounty)))
                .singleElement().satisfies(step -> assertThat(step.finished()).isTrue());
        assertThat(log.find(quest.id()).orElseThrow().done(0)).isTrue();
    }

    @Test
    void a_letter_counts_only_carried_into_the_neighbour() {
        var letter = new LetterErrand();
        var neighbour = new Position(1600, 64, 2000);
        var quest = take(letter, List.of(new Lead.Neighbour("Vila Nova", neighbour, 600)));
        var inside = new Position(neighbour.x() + 20, 64, neighbour.z());

        assertThat(log.advance(PLAYER, new Deed.Arrived(inside, Set.of()), plans(letter))).as("no letter").isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Arrived(inside, Set.of(quest.id() + 1)), plans(letter))).as("another letter").isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Arrived(new Position(neighbour.x() + 25, 64, neighbour.z()), Set.of(quest.id())),
                plans(letter))).as("not there yet").isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Arrived(inside, Set.of(quest.id())), plans(letter))).hasSize(1);
    }

    @Test
    void a_tale_counts_once_the_player_stands_at_the_spot() {
        var tale = new TaleErrand();
        var quest = take(tale, List.of(new Lead.Tavern(CENTER)));
        var spot = quest.places().get(TaleErrand.CACHE).at();

        assertThat(log.advance(PLAYER, new Deed.Arrived(new Position(spot.x() + 9, 0, spot.z()), Set.of()), plans(tale))).isEmpty();
        assertThat(log.advance(PLAYER, new Deed.Arrived(new Position(spot.x() + 5, 90, spot.z() + 5), Set.of()), plans(tale))).hasSize(1);
    }

    @Test
    void steps_out_in_the_world_are_never_done_by_talking_and_bringing_is_asked_of_the_giver() {
        var tale = new TaleErrand();
        var quest = take(tale, List.of(new Lead.Tavern(CENTER)));
        assertThat(log.waiting(PLAYER, quest.giver(), plans(tale))).isEmpty();
        assertThat(log.talk(PLAYER, quest.id(), quest.giver(), plans(tale))).isEmpty();

        var famine = new FamineErrand();
        var other = new QuestLog();
        var hungry = other.accept(PLAYER, ErrandsTest.offer(famine, List.of(new Lead.Hunger(2))), DAY, 4);
        assertThat(other.waiting(PLAYER, hungry.giver(), plans(famine))).hasSize(1);
        assertThat(other.talk(PLAYER, hungry.id(), hungry.giver(), plans(famine))).isPresent();
        assertThat(QuestLog.ripe(other.find(hungry.id()).orElseThrow(), plans(famine).apply(hungry))).isTrue();
    }

    @Test
    void a_deed_waiting_on_a_person_is_not_done_by_talking_to_them() {
        var giver = ErrandsTest.GUARD.id();
        var offer = new QuestOffer("test", QuestFixtures.VILLAGE, "test:deed", Map.of(QuestOffer.GIVER, giver), "",
                Map.of(Errands.HOME, Place.at(CENTER)));
        var step = new QuestPlan.Step(QuestOffer.GIVER, Line.of("h"), Line.of("s"), true,
                new Objective.Slay(Objective.Slay.MONSTER, 2, Errands.HOME, 10));
        var plan = new QuestPlan(Line.of("t"), Line.of("p"), List.of(step),
                List.of(new QuestPlan.Choice("done", Line.of("c"), Line.of("r"), List.of())), 3);
        var quest = log.accept(PLAYER, offer, DAY, 3);

        assertThat(log.waiting(PLAYER, giver, any -> plan)).isEmpty();
        assertThat(log.talk(PLAYER, quest.id(), giver, any -> plan)).isEmpty();
    }

    @Test
    void a_mission_out_in_the_world_points_at_its_place_then_at_the_giver() {
        var bounty = new HideoutErrand();
        var quest = take(bounty, List.of(new Lead.Hideout(SITE, 500)));
        var plan = plans(bounty).apply(quest);

        assertThat(QuestTargets.next(quest, plan)).containsExactly(new QuestTargets.Target(HideoutErrand.SITE, QuestTargets.Kind.GO));
        log.advance(PLAYER, new Deed.Cleared(SITE), plans(bounty));
        var now = log.find(quest.id()).orElseThrow();
        assertThat(QuestTargets.next(now, plan)).containsExactly(new QuestTargets.Target(QuestOffer.GIVER, QuestTargets.Kind.SETTLE));
    }

    @Test
    void the_places_and_tally_travel_with_the_mission_and_its_offer() {
        var quest = take(new HuntErrand(), List.of(new Lead.Sighted(9)));
        assertThat(quest.offer().places()).isEqualTo(quest.places()).containsKey(Errands.HOME);
        var restored = QuestLog.restore(log.state());
        assertThat(restored.find(quest.id()).orElseThrow().places()).isEqualTo(quest.places());
        assertThat(new Quest(1, "x", quest.village(), "o", PLAYER, quest.roles(), "", 0, 1, List.of(), Quest.State.ACTIVE, "")
                .places()).isEqualTo(Map.of());
    }
}
