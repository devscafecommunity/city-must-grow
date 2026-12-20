package com.devscafe.citymustgrow.core.quest;

import static com.devscafe.citymustgrow.core.quest.QuestFixtures.DAY;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.VILLAGE;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.names;
import static com.devscafe.citymustgrow.core.quest.QuestFixtures.people;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ErrandsTest {

    static final Position CENTER = new Position(1000, 64, 2000);
    static final Position SITE = new Position(1300, 70, 2400);
    static final Inhabitant GUARD = new Inhabitant(new InhabitantId(new UUID(99, 99)), "Rui", "Guarda", List.of(), Optional.empty(), 0,
            Inhabitant.State.LIVING, 0, Optional.empty(), Optional.of(ResourceId.parse("citymustgrow:guard")), Optional.empty());

    static QuestContext context(List<Lead> leads) {
        var folk = new ArrayList<>(people(6));
        folk.add(GUARD);
        return new QuestContext(VILLAGE, folk, DAY, CENTER, leads);
    }

    static QuestOffer offer(Errand errand, List<Lead> leads) {
        var offers = new ErrandSource(errand).offers(context(leads), SimRandom.seeded(5));
        assertThat(offers).as(errand.id()).hasSize(1);
        return offers.getFirst();
    }

    static QuestPlan plan(Errand errand, QuestOffer offer) {
        var folk = new ArrayList<>(people(6));
        folk.add(GUARD);
        return new ErrandSource(errand).plan(offer, names(folk));
    }

    @Test
    void no_errand_is_born_of_nothing() {
        for (var errand : Errands.ALL) {
            assertThat(new ErrandSource(errand).offers(context(List.of()), SimRandom.seeded(5))).as(errand.id()).isEmpty();
        }
    }

    @Test
    void every_errand_has_a_lead_that_makes_it_and_a_plan_of_one_needed_deed_settled_with_the_giver() {
        var leads = List.<Lead>of(new Lead.Hideout(SITE, 500), new Lead.Raided(DAY - 1), new Lead.Sighted(9), new Lead.Hunger(2),
                new Lead.Neighbour("Vila Nova", new Position(1600, 64, 2000), 600), new Lead.Tavern(CENTER));
        for (var errand : Errands.ALL) {
            var offer = offer(errand, leads);
            var plan = plan(errand, offer);
            assertThat(offer.origin()).startsWith(errand.id() + ":");
            assertThat(plan.steps()).hasSize(1);
            assertThat(plan.steps().getFirst().required()).isTrue();
            assertThat(plan.title().key()).isEqualTo("citymustgrow.quest." + errand.id() + ".title");
            assertThat(plan.title().args()).extracting(Line.Part::value).containsExactly(names(context(leads).people()).apply(offer.giver()));
            assertThat(plan.choices()).isNotEmpty().allSatisfy(choice -> assertThat(choice.effects())
                    .contains(new Effect.Chronicled("quest_" + errand.id())));
            assertThat(plan.days()).isPositive();
        }
    }

    @Test
    void the_bounty_falls_to_a_soldier_and_sends_the_player_to_the_hideout_to_clear_it() {
        var offer = offer(new HideoutErrand(), List.of(new Lead.Hideout(SITE, 500)));
        var plan = plan(new HideoutErrand(), offer);

        assertThat(offer.giver()).isEqualTo(GUARD.id());
        assertThat(offer.origin()).isEqualTo("hideout:1300,2400");
        assertThat(offer.places().get(HideoutErrand.SITE).at()).isEqualTo(SITE);
        assertThat(plan.steps().getFirst().objective()).isEqualTo(new Objective.Clear(HideoutErrand.SITE));
        assertThat(plan.steps().getFirst().role()).isEqualTo(HideoutErrand.SITE);
        assertThat(plan.steps().getFirst().hint().args().get(1)).isEqualTo(Line.Part.number(500));
        assertThat(plan.days()).isEqualTo(8);
        assertThat(plan.choices().getFirst().effects()).contains(new Effect.Emeralds(HideoutErrand.BOUNTY),
                new Effect.Loot("citymustgrow:quests/bounty"));
        assertThat(plan.choices().get(1).effects()).contains(new Effect.Shown(Conduct.Event.FAVOUR_DONE));
    }

    @Test
    void a_raid_gives_a_mission_only_while_it_is_fresh() {
        var fresh = new ErrandSource(new RaidErrand()).offers(context(List.of(new Lead.Raided(DAY - RaidErrand.FRESH_DAYS))), SimRandom.seeded(1));
        var stale = new ErrandSource(new RaidErrand()).offers(context(List.of(new Lead.Raided(DAY - RaidErrand.FRESH_DAYS - 1))),
                SimRandom.seeded(1));

        assertThat(fresh).hasSize(1);
        assertThat(stale).isEmpty();
        var objective = plan(new RaidErrand(), fresh.getFirst()).steps().getFirst().objective();
        assertThat(objective).isEqualTo(new Objective.Slay(Objective.Slay.BANDIT, 3, Errands.HOME, 192));
    }

    @Test
    void a_hunt_needs_a_watch_that_saw_many_foes() {
        assertThat(new ErrandSource(new HuntErrand()).offers(context(List.of(new Lead.Sighted(5))), SimRandom.seeded(1))).isEmpty();
        var offer = offer(new HuntErrand(), List.of(new Lead.Sighted(6)));
        var step = plan(new HuntErrand(), offer).steps().getFirst();

        assertThat(step.objective()).isEqualTo(new Objective.Slay(Objective.Slay.MONSTER, 8, Errands.HOME, 96));
        assertThat(step.hint().args()).endsWith(Line.Part.number(8), Line.Part.number(0));
        assertThat(step.hintAt(3).args()).endsWith(Line.Part.number(8), Line.Part.number(3));
        assertThat(step.hintAt(99).args().getLast()).isEqualTo(Line.Part.number(8));
        assertThat(plan(new HuntErrand(), offer).choices().getFirst().effects()).contains(new Effect.Practise(Practice.MELEE_KILL, 3));
    }

    @Test
    void a_hungry_village_asks_for_one_food_it_eats_to_be_brought_to_the_giver() {
        assertThat(new ErrandSource(new FamineErrand()).offers(context(List.of(new Lead.Hunger(0))), SimRandom.seeded(1))).isEmpty();
        var offer = offer(new FamineErrand(), List.of(new Lead.Hunger(3)));
        var step = plan(new FamineErrand(), offer).steps().getFirst();

        assertThat(FamineErrand.FOODS).contains(offer.twist());
        assertThat(step.objective()).isEqualTo(new Objective.Bring(offer.twist(), 16));
        assertThat(step.role()).isEqualTo(QuestOffer.GIVER);
        assertThat(step.hint().args()).contains(Line.Part.of(Line.Kind.ITEM, offer.twist()));
    }

    @Test
    void a_letter_goes_to_the_nearest_neighbour_handed_when_taken_with_days_by_the_distance() {
        var near = new Lead.Neighbour("Vila Nova", new Position(1600, 64, 2000), 600);
        var far = new Lead.Neighbour("Longe", new Position(5000, 64, 2000), 4000);
        var offer = offer(new LetterErrand(), List.of(near, far));
        var plan = plan(new LetterErrand(), offer);

        assertThat(offer.places().get(LetterErrand.NEIGHBOUR)).isEqualTo(new Place(near.center(), "Vila Nova"));
        assertThat(plan.given()).containsExactly(new Effect.Letter(LetterErrand.NEIGHBOUR));
        assertThat(plan.steps().getFirst().objective()).isEqualTo(new Objective.Deliver(LetterErrand.NEIGHBOUR, 24));
        assertThat(plan.days()).isEqualTo(3 + 600 / 250);
        assertThat(new LetterErrand().days(offer(new LetterErrand(), List.of(far)))).isEqualTo(8);
    }

    @Test
    void a_tale_sends_the_player_into_the_wilds_within_its_bounds_the_same_spot_for_the_same_draw() {
        for (long seed = 0; seed < 200; seed++) {
            var offers = new ErrandSource(new TaleErrand()).offers(context(List.of(new Lead.Tavern(CENTER))), SimRandom.seeded(seed));
            var again = new ErrandSource(new TaleErrand()).offers(context(List.of(new Lead.Tavern(CENTER))), SimRandom.seeded(seed));
            int far = offers.getFirst().places().get(TaleErrand.CACHE).distance(CENTER);
            assertThat(far).isBetween(TaleErrand.NEAREST - 1, TaleErrand.FARTHEST + 1);
            assertThat(offers).isEqualTo(again);
        }
    }

    @Test
    void an_errand_of_an_empty_village_has_nobody_to_ask() {
        var empty = new QuestContext(VILLAGE, List.of(), DAY, CENTER, List.of(new Lead.Hunger(4)));
        assertThat(new ErrandSource(new FamineErrand()).offers(empty, SimRandom.seeded(1))).isEmpty();
    }

    @Test
    void anyone_grown_asks_when_no_soldier_lives_there() {
        var context = new QuestContext(VILLAGE, people(4), DAY, CENTER, List.of(new Lead.Sighted(10)));
        var offers = new ErrandSource(new HuntErrand()).offers(context, SimRandom.seeded(1));
        assertThat(offers).hasSize(1);
        assertThat(people(4)).extracting(Inhabitant::id).contains(offers.getFirst().giver());
    }
}
