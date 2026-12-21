package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The hunt (decision missoes §11): the village's watch saw many foes come in its last days
 * ({@link #SIGHTED} or more), and one of its soldiers asks the player to thin them out round the
 * village, by night as they come: {@link #COUNT} monsters killed near it. Pays in emeralds and what
 * the fight teaches (combat practice), or done for nothing.
 */
public final class HuntErrand implements Errand {

    public static final String ID = "hunt";
    public static final long SIGHTED = 6;
    public static final int COUNT = 8;
    public static final int RADIUS = 96;
    public static final int DAYS = 4;
    public static final int PAY = 3;
    public static final int PRACTICE = 3;
    static final int PAID = 8;
    static final int FREE = 14;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Optional<Draft> draft(QuestContext context, SimRandom random) {
        return context.leads(Lead.Sighted.class).stream().filter(sighted -> sighted.foes() >= SIGHTED).findFirst()
                .map(sighted -> new Draft(Errands.own(context), Map.of(Errands.HOME, Place.at(context.center())), ""));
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
        return new Objective.Slay(Objective.Slay.MONSTER, COUNT, Errands.HOME, RADIUS);
    }

    @Override
    public List<Line.Part> words(QuestOffer offer) {
        return List.of();
    }

    @Override
    public List<Ending> endings(QuestOffer offer) {
        return List.of(
                new Ending("reward", List.of(new Effect.Emeralds(PAY), new Effect.Practise(Practice.MELEE_KILL, PRACTICE),
                        new Effect.Relation(QuestOffer.GIVER, PAID))),
                new Ending("no_pay", List.of(new Effect.Relation(QuestOffer.GIVER, FREE), new Effect.Shown(Conduct.Event.FAVOUR_DONE))));
    }
}
