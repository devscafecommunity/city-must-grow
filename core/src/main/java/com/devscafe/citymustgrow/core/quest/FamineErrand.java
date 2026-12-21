package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Hungry days (decision missoes §11): the village has been short of food, and someone asks the
 * player to bring {@link #COUNT} of a food it eats (drawn from {@link #FOODS}); what is handed goes
 * into the village's store at once. Given (gratitude, the gift seen) or sold for a few emeralds.
 */
public final class FamineErrand implements Errand {

    public static final String ID = "famine";
    public static final List<String> FOODS = List.of("minecraft:bread", "minecraft:baked_potato", "minecraft:cooked_cod",
            "minecraft:carrot");
    public static final int COUNT = 16;
    public static final int DAYS = 4;
    public static final int PRICE = 4;
    static final int GIVEN = 15;
    static final int SOLD = 4;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Optional<Draft> draft(QuestContext context, SimRandom random) {
        return context.leads(Lead.Hunger.class).stream().filter(hunger -> hunger.days() > 0).findFirst()
                .map(hunger -> new Draft(Errands.own(context), Map.of(), FOODS.get(random.nextInt(FOODS.size()))));
    }

    @Override
    public int days(QuestOffer offer) {
        return DAYS;
    }

    @Override
    public Objective objective(QuestOffer offer) {
        return new Objective.Bring(offer.twist(), COUNT);
    }

    @Override
    public List<Line.Part> words(QuestOffer offer) {
        return List.of(Line.Part.number(COUNT), Line.Part.of(Line.Kind.ITEM, offer.twist()));
    }

    @Override
    public List<Ending> endings(QuestOffer offer) {
        return List.of(
                new Ending("gift", List.of(new Effect.Relation(QuestOffer.GIVER, GIVEN), new Effect.Shown(Conduct.Event.GIFT))),
                new Ending("sell", List.of(new Effect.Emeralds(PRICE), new Effect.Relation(QuestOffer.GIVER, SOLD))));
    }
}
