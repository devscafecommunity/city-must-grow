package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The bounty on a hideout (decision missoes §11, «Covil»): a bandits' hideout stands near enough to
 * raid the village, and one of its soldiers asks the player to clear it (its chief killed). One
 * mission at a time for each hideout, whichever village asks. Paid from the treasury and a share of
 * the loot, or done for nothing (the giver's gratitude, the favour seen).
 */
public final class HideoutErrand implements Errand {

    public static final String ID = "hideout";
    /** The hideout's site, among the mission's places. */
    public static final String SITE = "hideout";
    public static final int DAYS = 8;
    public static final int BOUNTY = 8;
    public static final String LOOT = "citymustgrow:quests/bounty";
    static final int PAID = 10;
    static final int FREE = 20;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Optional<Draft> draft(QuestContext context, SimRandom random) {
        return context.leads(Lead.Hideout.class).stream().findFirst().map(hideout -> new Draft(Errands.key(hideout.site()),
                Map.of(SITE, Place.at(hideout.site()), Errands.HOME, Place.at(context.center())), ""));
    }

    @Override
    public Predicate<Inhabitant> asks() {
        return Inhabitant::soldier;
    }

    @Override
    public int days(QuestOffer offer) {
        return DAYS;
    }

    @Override
    public Objective objective(QuestOffer offer) {
        return new Objective.Clear(SITE);
    }

    @Override
    public List<Line.Part> words(QuestOffer offer) {
        return List.of(Line.Part.number(Errands.distance(offer, SITE)));
    }

    @Override
    public List<Ending> endings(QuestOffer offer) {
        return List.of(
                new Ending("bounty", List.of(new Effect.Emeralds(BOUNTY), new Effect.Loot(LOOT), new Effect.Relation(QuestOffer.GIVER, PAID))),
                new Ending("no_pay", List.of(new Effect.Relation(QuestOffer.GIVER, FREE), new Effect.Shown(Conduct.Event.FAVOUR_DONE))));
    }
}
