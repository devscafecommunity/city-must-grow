package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.social.Line;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The letter (decision missoes §11, «Amor» and the network's ties): someone has word for the nearest
 * neighbour village and hands the player a sealed letter; it counts once the player reaches that
 * village's center carrying it (it is then handed over). The farther the neighbour, the more days.
 */
public final class LetterErrand implements Errand {

    public static final String ID = "letter";
    /** The neighbour village, among the mission's places. */
    public static final String NEIGHBOUR = "neighbour";
    public static final int RADIUS = 24;
    public static final int PAY = 3;
    public static final int PRACTICE = 5;
    static final int BASE_DAYS = 3;
    static final int BLOCKS_A_DAY = 250;
    static final int MOST_DAYS = 8;
    static final int THANKED = 10;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Optional<Draft> draft(QuestContext context, SimRandom random) {
        return context.leads(Lead.Neighbour.class).stream().findFirst().map(neighbour -> new Draft(
                Errands.own(context) + ">" + Errands.key(neighbour.center()),
                Map.of(NEIGHBOUR, new Place(neighbour.center(), neighbour.name()), Errands.HOME, Place.at(context.center())), ""));
    }

    @Override
    public int days(QuestOffer offer) {
        return Math.min(MOST_DAYS, BASE_DAYS + Errands.distance(offer, NEIGHBOUR) / BLOCKS_A_DAY);
    }

    @Override
    public Objective objective(QuestOffer offer) {
        return new Objective.Deliver(NEIGHBOUR, RADIUS);
    }

    @Override
    public List<Line.Part> words(QuestOffer offer) {
        var neighbour = offer.places().get(NEIGHBOUR);
        return List.of(Line.Part.text(neighbour == null ? "?" : neighbour.name()));
    }

    @Override
    public List<Effect> given(QuestOffer offer) {
        return List.of(new Effect.Letter(NEIGHBOUR));
    }

    @Override
    public List<Ending> endings(QuestOffer offer) {
        return List.of(new Ending("delivered", List.of(new Effect.Emeralds(PAY), new Effect.Relation(QuestOffer.GIVER, THANKED),
                new Effect.Practise(Practice.RELATION_GAINED, PRACTICE))));
    }
}
