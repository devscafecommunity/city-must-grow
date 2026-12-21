package com.devscafe.citymustgrow.core.governance;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Collection;

/**
 * Where the Right to Rule may found a realm (decision direito-de-reinar §3): with governance on,
 * far from every village (its own land, not a neighbour's), and only by a player who is king of
 * fewer villages than the config allows.
 */
public final class Charter {

    /** Why a realm cannot be founded here; {@code GO} if it can. */
    public enum Verdict { GO, DISABLED, ALREADY_KING, TOO_NEAR }

    private Charter() {
    }

    /** The verdict on founding at {@code spot}, with villages at {@code centers}, by a king of {@code realms} villages. */
    public static Verdict verdict(GovernanceSettings settings, Position spot, Collection<Position> centers, int realms) {
        if (!settings.enabled()) {
            return Verdict.DISABLED;
        }
        if (realms >= settings.realmsPerPlayer()) {
            return Verdict.ALREADY_KING;
        }
        long least = (long) settings.foundingDistance() * settings.foundingDistance();
        return centers.stream().anyMatch(center -> center.horizontalDistanceSquared(spot) < least) ? Verdict.TOO_NEAR : Verdict.GO;
    }
}
