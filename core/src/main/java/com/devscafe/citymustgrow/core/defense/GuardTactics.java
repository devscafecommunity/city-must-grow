package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Utility AI of a village's guards. Every action a guard could take (intercept a threat, escort a
 * villager in danger, hold the rally point, patrol) gets a score from simple considerations:
 * distance, how close the threat is to the village and to villagers, whether the alarm is on.
 *
 * <p>Orders are given in three passes:
 * <ol>
 *   <li><b>Reserve</b>: whenever there is danger, someone stays with the villagers (one guard, or a
 *       third of them under alarm). The reserve is the guard least missed elsewhere: the one whose
 *       rally score loses least against its best alternative.</li>
 *   <li><b>Greedy</b>: the best (guard, action) pair left is taken, again and again. A job already
 *       taken is worth half as much to the next guard (so they spread out), escorts are exclusive.</li>
 *   <li><b>Squad</b>: against several threats, the interceptors first muster on the one of them
 *       nearest the village, then all strike the most dangerous threat together.</li>
 * </ol>
 * Ties break by id, so the same situation always gives the same orders.
 */
public final class GuardTactics {

    private static final double INTERCEPT_WEIGHT = 1.0;
    private static final double ESCORT_WEIGHT = 0.5;
    private static final double RALLY_WEIGHT_IN_DANGER = 0.3;
    private static final double RALLY_WEIGHT_UNDER_ALARM = 0.9;
    private static final double PATROL_SCORE = 0.05;
    /** Each guard already doing a job halves what it is worth to the next one. */
    private static final double CROWDING = 0.5;
    private static final double BASE_DANGER = 0.4;
    private static final double DANGER_PER_CLOSENESS_TO_VILLAGE = 0.3;
    private static final double DANGER_PER_EXPOSED_VILLAGER = 0.15;
    /** A threat this close to the rally point counts as fully at the village. */
    private static final int VILLAGE_DANGER_RANGE = 32;
    /** Under alarm, one guard in this many stays at the rally point. */
    private static final int RESERVE_SHARE_UNDER_ALARM = 3;

    /** A candidate action: guards competing for the same {@code job} crowd each other. */
    private record Option(Object job, boolean exclusive, double score, GuardOrder order) {
    }

    private record Rally() {
    }

    private record Choice(Actor guard, Option option) {
    }

    private final DefenseSettings settings;

    public GuardTactics(DefenseSettings settings) {
        this.settings = settings;
    }

    /** One order per guard, by guard id. */
    public List<GuardOrder> plan(Situation situation, List<Threat> threats, boolean alarm, Squad squad) {
        var guards = Actor.byId(situation.guards());
        if (threats.isEmpty()) {
            squad.standDown();
        }
        if (threats.isEmpty() && !alarm) {
            return guards.stream().<GuardOrder>map(guard -> new GuardOrder.Patrol(guard.id())).toList();
        }
        var picture = new Picture(situation, threats.stream().sorted(Comparator.comparing(Threat::id)).toList(), alarm);
        var orders = new TreeMap<UUID, GuardOrder>();
        var free = new ArrayList<>(guards);
        int reserve = reserve(picture, free, orders);
        assignGreedily(picture, free, orders, reserve);
        formSquad(picture, guards, orders, squad);
        return List.copyOf(orders.values());
    }

    /** Puts the reserve at the rally point; returns how many guards it took. */
    private int reserve(Picture picture, List<Actor> free, Map<UUID, GuardOrder> orders) {
        var reserve = free.stream()
                .sorted(Comparator.comparingDouble((Actor guard) -> -picture.reluctanceToLeave(guard))
                        .thenComparing(Actor::id))
                .limit(reserveSize(free.size(), picture.alarm))
                .toList();
        reserve.forEach(guard -> orders.put(guard.id(), new GuardOrder.HoldRally(guard.id(), picture.rally())));
        free.removeAll(reserve);
        return reserve.size();
    }

    /** Under alarm a third of the guards (at least one); otherwise one, unless it is the only guard. */
    private static int reserveSize(int guards, boolean alarm) {
        return alarm ? Math.max(1, guards / RESERVE_SHARE_UNDER_ALARM) : Math.min(1, guards - 1);
    }

    /** The reserve already holds the rally point: the next guard there is worth less. */
    private void assignGreedily(Picture picture, List<Actor> free, Map<UUID, GuardOrder> orders, int reserve) {
        var taken = new HashMap<Object, Integer>(Map.of(new Rally(), reserve));
        while (!free.isEmpty()) {
            var best = free.stream()
                    .flatMap(guard -> picture.options(guard).stream().map(option -> new Choice(guard, option)))
                    .map(choice -> crowded(choice, taken))
                    .reduce((a, b) -> b.option().score() > a.option().score() ? b : a)
                    .orElseThrow();
            orders.put(best.guard().id(), best.option().order());
            taken.merge(best.option().job(), 1, Integer::sum);
            free.remove(best.guard());
        }
    }

    private static Choice crowded(Choice choice, Map<Object, Integer> taken) {
        int others = choice.option().job() == null ? 0 : taken.getOrDefault(choice.option().job(), 0);
        double factor = choice.option().exclusive() && others > 0 ? 0 : Math.pow(CROWDING, others);
        var option = choice.option();
        return new Choice(choice.guard(), new Option(option.job(), option.exclusive(), option.score() * factor, option.order()));
    }

    private void formSquad(Picture picture, List<Actor> guards, Map<UUID, GuardOrder> orders, Squad squad) {
        var members = guards.stream().filter(guard -> orders.get(guard.id()) instanceof GuardOrder.Intercept).toList();
        if (picture.threats.size() < settings.squadThreshold() || members.size() < 2) {
            return;
        }
        var point = members.stream()
                .min(Comparator.comparingLong((Actor guard) -> guard.position().distanceSquared(picture.rally()))
                        .thenComparing(Actor::id))
                .orElseThrow().position();
        if (members.stream().allMatch(member -> member.isWithin(point, settings.musterRadius()))) {
            squad.engage();
        }
        var target = picture.mostDangerous();
        members.forEach(member -> orders.put(member.id(), squad.phase() == Squad.Phase.ENGAGED
                ? new GuardOrder.Intercept(member.id(), target.id(), target.position())
                : new GuardOrder.Muster(member.id(), point)));
    }

    /** The situation as the guards see it, with the per-threat danger worked out once. */
    private final class Picture {

        private final Situation situation;
        private final List<Threat> threats;
        private final boolean alarm;
        private final List<Actor> exposed;
        private final Map<UUID, Double> danger = new HashMap<>();

        Picture(Situation situation, List<Threat> threats, boolean alarm) {
            this.situation = situation;
            this.threats = threats;
            this.alarm = alarm;
            this.exposed = Actor.byId(situation.civilians()).stream()
                    .filter(civilian -> threats.stream().anyMatch(threat -> civilian.isWithin(threat.position(),
                            settings.dangerRadius())))
                    .toList();
            threats.forEach(threat -> danger.put(threat.id(), dangerOf(threat)));
        }

        Position rally() {
            return situation.rally();
        }

        Threat mostDangerous() {
            return threats.stream()
                    .filter(threat -> !situation.meleeUnsafe().contains(threat.id()))
                    .min(Comparator.comparingDouble((Threat threat) -> -danger.get(threat.id())).thenComparing(Threat::id))
                    .orElseThrow();
        }

        List<Option> options(Actor guard) {
            return Stream.of(intercepts(guard), escorts(guard), Stream.of(holdRally(guard), patrol(guard)))
                    .flatMap(options -> options)
                    .toList();
        }

        /** How much the village would lose if this guard left the rally point for its best other job. */
        double reluctanceToLeave(Actor guard) {
            double elsewhere = Stream.concat(intercepts(guard), escorts(guard))
                    .mapToDouble(Option::score)
                    .max().orElse(PATROL_SCORE);
            return holdRally(guard).score() - elsewhere;
        }

        private Stream<Option> intercepts(Actor guard) {
            return threats.stream().filter(threat -> !situation.meleeUnsafe().contains(threat.id()))
                    .map(threat -> new Option(threat.id(), false,
                    INTERCEPT_WEIGHT * danger.get(threat.id()) * nearness(guard.position(), threat.position()),
                    new GuardOrder.Intercept(guard.id(), threat.id(), threat.position())));
        }

        private Stream<Option> escorts(Actor guard) {
            return exposed.stream().map(civilian -> new Option(civilian.id(), true,
                    ESCORT_WEIGHT * nearness(guard.position(), civilian.position()),
                    new GuardOrder.Escort(guard.id(), civilian.id(), civilian.position())));
        }

        private Option holdRally(Actor guard) {
            double weight = alarm ? RALLY_WEIGHT_UNDER_ALARM : RALLY_WEIGHT_IN_DANGER;
            return new Option(new Rally(), false, weight * nearness(guard.position(), rally()),
                    new GuardOrder.HoldRally(guard.id(), rally()));
        }

        private Option patrol(Actor guard) {
            return new Option(null, false, PATROL_SCORE, new GuardOrder.Patrol(guard.id()));
        }

        /** Between 0.4 and 1: worse near the village and near villagers. */
        private double dangerOf(Threat threat) {
            long exposedNear = exposed.stream()
                    .filter(civilian -> civilian.isWithin(threat.position(), settings.dangerRadius()))
                    .count();
            double danger = BASE_DANGER
                    + DANGER_PER_CLOSENESS_TO_VILLAGE * closeness(threat.position(), rally(), VILLAGE_DANGER_RANGE)
                    + DANGER_PER_EXPOSED_VILLAGER * exposedNear;
            return Math.min(1.0, danger);
        }

        /** Between 0.5 (out of range) and 1 (right here): far jobs still beat doing nothing. */
        private double nearness(Position from, Position to) {
            return 0.5 + 0.5 * closeness(from, to, settings.utilityRange());
        }
    }

    /** 1 at distance 0, falling linearly to 0 at {@code range} and beyond. */
    private static double closeness(Position from, Position to, int range) {
        return Math.max(0.0, 1.0 - Math.sqrt(from.distanceSquared(to)) / range);
    }
}
