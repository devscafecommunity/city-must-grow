package com.devscafe.citymustgrow.core.party;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;

/**
 * A beaten bandit who gave in (decision mestre-da-caravana §5), kept bound in the caravan: no
 * body, a line of the party's roll, until released, won over or ransomed.
 *
 * @param id      unique in the party: {@code p<number>}
 * @param persona the bandit's persona ({@code citymustgrow:bandit/looter})
 * @param tier    their troop's tier: what a ransom is worth
 * @param since   the day they were taken
 * @param triedOn the last day the player asked them to join ({@link #NEVER} if never)
 */
public record Prisoner(String id, ResourceId persona, int tier, long since, long triedOn) {

    /** Never asked to join. */
    public static final long NEVER = Long.MIN_VALUE;

    public Prisoner {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(persona, "persona");
        if (tier < 1) {
            throw new IllegalArgumentException("a prisoner's tier is 1 or more: " + id + " " + tier);
        }
    }

    /** Days held by {@code today}. */
    public long daysHeld(long today) {
        return Math.max(0, today - since);
    }

    /** Whether they may be asked to join on {@code today}: once a day. */
    public boolean mayBeAsked(long today) {
        return triedOn != today;
    }
}
