package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The traveller's tale (decision missoes §11, «Mapa»): a village with a tavern hears from the
 * travellers who stop there (the bard, the merchant) of something hidden out in the wilds, and
 * someone asks the player to go and see: a spot {@link #NEAREST} to {@link #FARTHEST} blocks off,
 * drawn anew each time the board is. Nothing is built there (decision missoes §4): what is found is
 * told when the player gets there, and shared out with the giver. Kept whole (a skill book and some
 * coin, from a loot table) or shared with the village (the book, its gratitude, the coin to its store).
 */
public final class TaleErrand implements Errand {

    public static final String ID = "tale";
    /** The spot the tale told of, among the mission's places. */
    public static final String CACHE = "cache";
    public static final int NEAREST = 120;
    public static final int FARTHEST = 280;
    public static final int RADIUS = 8;
    public static final int DAYS = 5;
    public static final String KEEP_LOOT = "citymustgrow:quests/tale_cache";
    public static final String SHARE_LOOT = "citymustgrow:quests/tale_book";
    public static final int SHARED = 6;
    static final int THANKED = 12;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public Optional<Draft> draft(QuestContext context, SimRandom random) {
        return context.leads(Lead.Tavern.class).stream().findFirst().map(tavern -> {
            double angle = random.nextDouble() * 2 * Math.PI;
            int far = NEAREST + random.nextInt(FARTHEST - NEAREST + 1);
            var home = context.center();
            var spot = new Position(home.x() + (int) Math.round(StrictMath.cos(angle) * far), home.y(),
                    home.z() + (int) Math.round(StrictMath.sin(angle) * far));
            return new Draft(Errands.own(context) + ":" + Errands.key(spot), Map.of(CACHE, Place.at(spot), Errands.HOME, Place.at(home)), "");
        });
    }

    @Override
    public int days(QuestOffer offer) {
        return DAYS;
    }

    @Override
    public Objective objective(QuestOffer offer) {
        return new Objective.Reach(CACHE, RADIUS);
    }

    @Override
    public List<Line.Part> words(QuestOffer offer) {
        return List.of(Line.Part.number(Errands.distance(offer, CACHE)));
    }

    @Override
    public List<Ending> endings(QuestOffer offer) {
        return List.of(
                new Ending("keep", List.of(new Effect.Loot(KEEP_LOOT))),
                new Ending("share", List.of(new Effect.Loot(SHARE_LOOT), new Effect.Stock("emerald", SHARED),
                        new Effect.Relation(QuestOffer.GIVER, THANKED), new Effect.Shown(Conduct.Event.GIFT))));
    }
}
