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
 *
 * <p>When the village is calm, guards go about their vanilla life by day. At night they split
 * (taking turns, night after night): half walk a round along the village's refuges (or around the
 * rally point when there is none), the others rest at a refuge. A lone guard always walks.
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
    /** A night round moves on to the next waypoint this often (20 s). */
    static final long ROUND_LEG_TICKS = 400;
    /** Without refuges to visit, the round circles the rally point this far out. */
    static final int ROUND_RADIUS = 16;
    private static final long DAY_TICKS = 24_000;

    /** A candidate action: guards competing for the same {@code job} crowd each other. */
    private record Option(Object job, boolean exclusive, double score, GuardOrder order) {
    }

    /** Holding one refuge (the rally point or a shelter): guards there crowd each other. */
    private record Hold(Position point) {
    }

    private record Choice(Actor guard, Option option) {
    }

    private final DefenseSettings settings;

    public GuardTactics(DefenseSettings settings) {
        this.settings = settings;
    }

    /** One order per guard, by guard id; the reserve holds the rally point. */
    public List<GuardOrder> plan(Situation situation, List<Threat> threats, boolean alarm, Squad squad) {
        return plan(situation, threats, alarm, squad, List.of(situation.rally()));
    }

    /**
     * One order per guard, by guard id. The reserve spreads over {@code holdPoints} (the refuges
     * where villagers gather, busiest first), one guard per point in turn.
     */
    public List<GuardOrder> plan(Situation situation, List<Threat> threats, boolean alarm, Squad squad,
                                 List<Position> holdPoints) {
        var guards = Actor.byId(situation.guards());
        if (threats.isEmpty()) {
            squad.standDown();
        }
        if (threats.isEmpty() && !alarm) {
            return situation.night() ? nightWatch(situation, guards)
                    : guards.stream().<GuardOrder>map(guard -> new GuardOrder.Patrol(guard.id())).toList();
        }
        var points = holdPoints.isEmpty() ? List.of(situation.rally()) : List.copyOf(holdPoints);
        var picture = new Picture(situation, threats.stream().sorted(Comparator.comparing(Threat::id)).toList(), alarm,
                points);
        var orders = new TreeMap<UUID, GuardOrder>();
        var free = new ArrayList<>(guards);
        var reserve = reserve(picture, free, orders);
        assignGreedily(picture, free, orders, reserve);
        formSquad(picture, guards, orders, squad);
        return List.copyOf(orders.values());
    }

    /** Puts the reserve at the hold points, busiest first; returns how many guards hold each. */
    private Map<Object, Integer> reserve(Picture picture, List<Actor> free, Map<UUID, GuardOrder> orders) {
        var holdPoints = picture.holdPoints;
        var reserve = free.stream()
                .sorted(Comparator.comparingDouble((Actor guard) -> -picture.reluctanceToLeave(guard))
                        .thenComparing(Actor::id))
                .limit(reserveSize(free.size(), picture.alarm))
                .toList();
        var held = new HashMap<Object, Integer>();
        for (int i = 0; i < reserve.size(); i++) {
            var guard = reserve.get(i);
            var point = holdPoints.get(i % holdPoints.size());
            orders.put(guard.id(), new GuardOrder.HoldRally(guard.id(), point));
            held.merge(new Hold(point), 1, Integer::sum);
        }
        free.removeAll(reserve);
        return held;
    }

    /** Calm night: half the guards walk the round, the others rest; who does what swaps every night. */
    private static List<GuardOrder> nightWatch(Situation situation, List<Actor> guards) {
        var route = roundRoute(situation);
        var rest = situation.shelters().stream().sorted()
                .min(Comparator.comparingLong(shelter -> shelter.distanceSquared(situation.rally())))
                .orElse(situation.rally());
        long night = situation.now() / DAY_TICKS;
        long leg = situation.now() / ROUND_LEG_TICKS;
        var orders = new ArrayList<GuardOrder>();
        for (int i = 0; i < guards.size(); i++) {
            var guard = guards.get(i);
            boolean onRound = guards.size() == 1 || (i + night) % 2 == 0;
            orders.add(onRound
                    ? new GuardOrder.Round(guard.id(), route.get((int) ((leg + i) % route.size())))
                    : new GuardOrder.Rest(guard.id(), rest));
        }
        return orders;
    }

    /** The refuges, or the four points around the rally point when it is the only one. */
    static List<Position> roundRoute(Situation situation) {
        var refuges = Refuges.of(situation);
        if (refuges.size() > 1) {
            return refuges;
        }
        var rally = situation.rally();
        return List.of(new Position(rally.x() + ROUND_RADIUS, rally.y(), rally.z()),
                new Position(rally.x(), rally.y(), rally.z() + ROUND_RADIUS),
                new Position(rally.x() - ROUND_RADIUS, rally.y(), rally.z()),
                new Position(rally.x(), rally.y(), rally.z() - ROUND_RADIUS));
    }

    /** Under alarm a third of the guards (at least one); otherwise one, unless it is the only guard. */
    private static int reserveSize(int guards, boolean alarm) {
        // Never more than there are: a village whose last guard just fell has no reserve at all.
        int wanted = alarm ? Math.max(1, guards / RESERVE_SHARE_UNDER_ALARM) : Math.min(1, guards - 1);
        return Math.clamp(wanted, 0, guards);
    }

    /** The reserve already holds its points: the next guard at one of them is worth less there. */
    private void assignGreedily(Picture picture, List<Actor> free, Map<UUID, GuardOrder> orders,
                                Map<Object, Integer> reserve) {
        var taken = new HashMap<Object, Integer>(reserve);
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
        private final List<Position> holdPoints;

        Picture(Situation situation, List<Threat> threats, boolean alarm, List<Position> holdPoints) {
            this.situation = situation;
            this.threats = threats;
            this.alarm = alarm;
            this.holdPoints = holdPoints;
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
            return Stream.of(intercepts(guard), escorts(guard), holds(guard), Stream.of(patrol(guard)))
                    .flatMap(options -> options)
                    .toList();
        }

        /** How much the village would lose if this guard left the rally point for its best other job. */
        double reluctanceToLeave(Actor guard) {
            double elsewhere = Stream.concat(intercepts(guard), escorts(guard))
                    .mapToDouble(Option::score)
                    .max().orElse(PATROL_SCORE);
            return holds(guard).mapToDouble(Option::score).max().orElse(0) - elsewhere;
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

        /** Holding each refuge where villagers gather (the rally point when there is no other). */
        private Stream<Option> holds(Actor guard) {
            double weight = alarm ? RALLY_WEIGHT_UNDER_ALARM : RALLY_WEIGHT_IN_DANGER;
            return holdPoints.stream().map(point -> new Option(new Hold(point), false,
                    weight * nearness(guard.position(), point), new GuardOrder.HoldRally(guard.id(), point)));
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
