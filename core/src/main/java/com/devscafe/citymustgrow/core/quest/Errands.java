package com.devscafe.citymustgrow.core.quest;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;

/**
 * Every kind of errand (decision missoes §11), in the order the board reads them, and what they
 * share: the name of the village's own place, and how far off a place is from it.
 */
public final class Errands {

    /** The village's center, among a mission's places: what distances are told from. */
    public static final String HOME = "home";

    /** The kinds, each a row: what it reads, asks and gives is in its own class. */
    public static final List<Errand> ALL = List.of(new HideoutErrand(), new RaidErrand(), new HuntErrand(), new FamineErrand(),
            new LetterErrand(), new TaleErrand());

    private Errands() {
    }

    /** A source of missions for each kind. */
    public static List<QuestSource> sources() {
        return ALL.stream().map(ErrandSource::new).<QuestSource>map(source -> source).toList();
    }

    /** How far the place {@code name} of {@code offer} is from its village, in whole blocks; 0 if either is unknown. */
    static int distance(QuestOffer offer, String name) {
        var place = offer.places().get(name);
        var home = offer.places().get(HOME);
        return place == null || home == null ? 0 : place.distance(home.at());
    }

    /** The key of a village's own problem of some kind. */
    static String own(QuestContext context) {
        return context.village().value().toString();
    }

    /** The key of a place. */
    static String key(Position at) {
        return at.x() + "," + at.z();
    }
}
