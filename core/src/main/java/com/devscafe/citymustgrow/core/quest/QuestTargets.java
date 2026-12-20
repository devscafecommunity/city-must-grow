package com.devscafe.citymustgrow.core.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Where a mission sends the player next (decision missoes, «No mapa»): the people still to be heard
 * and the places still to go to (§11), those the mission needs first, then those one may ask if one likes; once every needed step is
 * done, the giver, to settle it, ahead of the rest. A finished mission sends nowhere. Read from the
 * plan its source makes again of the offer, so the same mission points at the same people always;
 * the server turns each part into a place on the kingdom's map.
 */
public final class QuestTargets {

    /** What the player does there. */
    public enum Kind {
        /** Hear someone out (a step of the plan). */
        TALK,
        /** Settle it with the giver. */
        SETTLE,
        /** Go to a place of the mission (its {@code role} names it): a hideout, a neighbour village. */
        GO
    }

    /** A part of the mission ({@code role}) and what to do with whoever plays it. */
    public record Target(String role, Kind kind) {
        public Target {
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(kind, "kind");
        }
    }

    private QuestTargets() {
    }

    /** Every place {@code quest} sends the player to, the most pressing first. */
    public static List<Target> next(Quest quest, QuestPlan plan) {
        if (!quest.active()) {
            return List.of();
        }
        var targets = new ArrayList<Target>();
        if (QuestLog.ripe(quest, plan)) {
            targets.add(new Target(QuestOffer.GIVER, Kind.SETTLE));
        }
        pending(quest, plan, true).forEach(targets::add);
        pending(quest, plan, false).forEach(targets::add);
        return List.copyOf(targets);
    }

    /** The most pressing place: where a march to the mission heads. */
    public static Optional<Target> first(Quest quest, QuestPlan plan) {
        return next(quest, plan).stream().findFirst();
    }

    /** Where a step sends the player: to its place, or to talk to its person. */
    private static Target target(QuestPlan.Step step) {
        return step.objective().goesTo().map(place -> new Target(place, Kind.GO)).orElseGet(() -> new Target(step.role(), Kind.TALK));
    }

    private static List<Target> pending(Quest quest, QuestPlan plan, boolean required) {
        return IntStream.range(0, plan.steps().size())
                .filter(index -> !quest.done(index) && plan.steps().get(index).required() == required)
                .mapToObj(index -> target(plan.steps().get(index)))
                .toList();
    }
}
