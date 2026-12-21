package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Locale;
import java.util.Objects;

/**
 * A travelling visitor who comes to the taverns for a few days now and then and moves on (decision
 * tavernas-e-mercenarios, fatia «taberna viva»): a wandering bard, a bookseller, a travelling
 * merchant (the mod's own, in place of vanilla's wandering trader). Written in data packs
 * ({@code visitor/<id>.json}).
 *
 * @param id      the file's id ({@code citymustgrow:bard})
 * @param kind    what they do in the tavern
 * @param persona how they look (an actor persona)
 * @param every   the length of their round, in days: they come at most once in it
 * @param chance  the chance, in percent, that they come in a round
 * @param minStay the fewest days they stay
 * @param maxStay the most days they stay (never more than the round)
 */
public record Visitor(ResourceId id, Kind kind, ResourceId persona, int every, int chance, int minStay, int maxStay) {

    /** What a visitor does in the tavern. */
    public enum Kind {
        /** Plays and tells the news of elsewhere; a song cheers whoever listens. */
        BARD,
        /** Sells books. */
        BOOKSELLER,
        /** Sells wares from afar. */
        MERCHANT;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public Visitor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(persona, "persona");
        if (every < 1 || chance < 0 || chance > 100 || minStay < 1 || maxStay < minStay || maxStay > every) {
            throw new IllegalArgumentException("a visitor's round of " + every + " days, " + chance + "% and a stay of "
                    + minStay + ".." + maxStay + " days do not fit");
        }
    }
}
