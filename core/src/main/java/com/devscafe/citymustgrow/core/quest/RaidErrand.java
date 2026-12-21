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
 * After the raid (decision missoes §11): bandits raided the village in its last days and took what
 * they could; one of its soldiers asks the player to make them pay, {@link #COUNT} of them killed
 * round the village (raiders come back to where they struck, the road's bands roam it). It lapses
 * {@link #FRESH_DAYS} days after the raid: by then the village has moved on.
 */
public final class RaidErrand implements Errand {

    public static final String ID = "raid";
    public static final int COUNT = 3;
    public static final int RADIUS = 192;
    public static final int FRESH_DAYS = 3;
    public static final int DAYS = 5;
    public static final int PAY = 4;
    static final int PAID = 10;
    static final int FREE = 18;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Optional<Draft> draft(QuestContext context, SimRandom random) {
        return context.leads(Lead.Raided.class).stream().filter(raid -> context.day() - raid.day() <= FRESH_DAYS).findFirst()
                .map(raid -> new Draft(Errands.own(context) + ":" + raid.day(), Map.of(Errands.HOME, Place.at(context.center())), ""));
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
        return new Objective.Slay(Objective.Slay.BANDIT, COUNT, Errands.HOME, RADIUS);
    }

    @Override
    public List<Line.Part> words(QuestOffer offer) {
        return List.of();
    }

    @Override
    public List<Ending> endings(QuestOffer offer) {
        return List.of(
                new Ending("reward", List.of(new Effect.Emeralds(PAY), new Effect.Relation(QuestOffer.GIVER, PAID))),
                new Ending("no_pay", List.of(new Effect.Relation(QuestOffer.GIVER, FREE), new Effect.Shown(Conduct.Event.FAVOUR_DONE))));
    }
}
