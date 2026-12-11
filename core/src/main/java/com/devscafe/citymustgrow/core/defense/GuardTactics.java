package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Utility AI of a village's guards. Every action a guard could take (intercept a threat, escort a
 * villager in danger, hold the rally point, patrol) gets a score from simple considerations:
 * distance, how close the threat is to the village and to villagers, whether the alarm is on.
 *
 * <p>Before anything else the archers man the posts ({@link #manPosts}): the top of an archer
 * tower, the walk of the wall. Calm, each holds a post while there is one free, spread out. With
 * threats known, a post is manned only where it is of use: a threat within {@link #POST_COVER}
 * blocks of it, and the archer no farther from the post than from that threat (walls are for
 * what is beyond them; a hostile already among the houses is fought on the ground). Under alarm
 * with nothing seen yet, they go up and wait.
 *
 * <p>The other guards get their orders in three passes:
 * <ol>
 *   <li><b>Reserve</b>: whenever there is danger, someone stays with the villagers (one guard, or a
 *       third of them under alarm). The reserve is the guard nearest the rally point (one out on its
 *       round would leave the villagers alone for the walk back), then the one least missed elsewhere:
 *       whose rally score loses least against its best alternative.</li>
 *   <li><b>Greedy</b>: the best (guard, action) pair left is taken, again and again. A job already
 *       taken is worth half as much to the next guard (so they spread out), escorts are exclusive.</li>
 *   <li><b>Squad</b>: against several threats, the interceptors first muster on the one of them
 *       nearest the village, then all strike the most dangerous threat together.</li>
 * </ol>
 * Ties break by id, so the same situation always gives the same orders.
 *
 * <p>Escorting is covering a villager's way to safety: a villager is exposed when a threat is close
 * to it or to its path to its refuge (the house it was told to hide in; the rally point if it has
 * no order), and the guard stands on that path between the threat and
 * the villager, so the villager runs past the guard instead of the guard chasing the villager.
 *
 * <p>The rounds are walked through {@link Rounds}: the route is a suggestion, and a guard with no
 * way to a point of it goes on to the next, or strolls a while. When the village is calm, day
 * and night, the first two guards walk the perimeter round
 * around the outer buildings, one each way (so between them they pass every point twice as often),
 * and the third walks the inner round around the village's heart, keeping its ways out clear
 * (second playtest: one guard on a plain ring was not a watch). Any guard beyond those goes about
 * its vanilla life by day; at night half of them, taking turns night after night, walk the
 * perimeter too while the others rest at the village's heart, or in the bunks of its garrison.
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
    /** Without a perimeter, rounds circle the rally point this far out: around the village, where threats come from. */
    static final int ROUND_RADIUS = 24;
    /** Points on the ring a round walks, in order. */
    static final int ROUND_POINTS = 8;
    /** Without an inner route, the inner round circles the rally point this far out. */
    static final int INNER_RADIUS = 10;
    static final int INNER_POINTS = 6;
    /** Guards with a round of their own: two on the perimeter (one each way), one on the inner round. */
    public static final int ROUND_GUARDS = 3;
    /** A covering guard stands this far from the path, towards the threat. */
    private static final int COVER_OFFSET = 2;
    /** Guards within this many blocks of each other count as equally near the rally point for the reserve. */
    private static final int RESERVE_STEP = 8;
    private static final long DAY_TICKS = 24_000;
    /** A post is manned against a threat this close to it: it will soon be within bowshot. */
    static final int POST_COVER = 24;
    /** An archer already on its post keeps it while a threat is this close: no going up and down as the threat wavers. */
    static final int POST_KEEP = 32;
    /** An archer this close to its post is on it. */
    private static final int ON_POST = 2;
    /** With nothing to shoot at, archers stand at least this far from each other if there are posts enough. */
    static final int POST_SPREAD = 16;
    /** What a post beside a manned one costs, in blocks of walking. */
    private static final double CROWDED_POST = 1_000;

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

    /** Rounds with no memory (each guard makes for the point after the one nearest to it), villagers bound for the rally point. */
    public List<GuardOrder> plan(Situation situation, List<Threat> threats, boolean alarm, Squad squad,
                                 List<Position> holdPoints) {
        return plan(situation, threats, alarm, squad, holdPoints, new Rounds(), Map.of());
    }

    /**
     * One order per guard, by guard id. The reserve spreads over {@code holdPoints} (the refuges
     * where villagers gather, busiest first), one guard per point in turn. Calm guards walk their
     * {@code rounds}; {@code refuges} is where each villager under orders is going, so the guards
     * cover its way there.
     */
    public List<GuardOrder> plan(Situation situation, List<Threat> threats, boolean alarm, Squad squad,
                                 List<Position> holdPoints, Rounds rounds, Map<UUID, Position> refuges) {
        var guards = Actor.byId(situation.guards());
        if (threats.isEmpty()) {
            squad.standDown();
        }
        if (threats.isEmpty() && !alarm) {
            return calmWatch(situation, guards, rounds);
        }
        var points = holdPoints.isEmpty() ? List.of(situation.rally()) : List.copyOf(holdPoints);
        var picture = new Picture(situation, threats.stream().sorted(Comparator.comparing(Threat::id)).toList(), alarm,
                points, refuges);
        var orders = new TreeMap<UUID, GuardOrder>(manPosts(situation, guards, picture.threats));
        var free = new ArrayList<>(guards.stream().filter(guard -> !orders.containsKey(guard.id())).toList());
        var reserve = reserve(picture, free, orders);
        assignGreedily(picture, free, orders, reserve);
        formSquad(picture, guards, orders, squad);
        return List.copyOf(orders.values());
    }

    /** Puts the reserve at the hold points, busiest first; returns how many guards hold each. */
    private Map<Object, Integer> reserve(Picture picture, List<Actor> free, Map<UUID, GuardOrder> orders) {
        var holdPoints = picture.holdPoints;
        var reserve = free.stream()
                .sorted(Comparator.comparingLong((Actor guard) -> reserveDistance(guard, picture.rally()))
                        .thenComparingDouble(guard -> -picture.reluctanceToLeave(guard))
                        .thenComparing(Actor::id))
                .limit(reserveSize(free.size(), picture.alarm))
                .toList();
        var held = new LinkedHashMap<Object, Integer>();
        for (int i = 0; i < reserve.size(); i++) {
            var guard = reserve.get(i);
            var point = holdPoints.get(i % holdPoints.size());
            orders.put(guard.id(), new GuardOrder.HoldRally(guard.id(), point));
            held.merge(new Hold(point), 1, Integer::sum);
        }
        free.removeAll(reserve);
        return held;
    }

    /**
     * The archers that hold a post, and which. The pair of archer and free post that costs least
     * is taken, again and again: the walk from the archer to the post, and with threats known how
     * far the post is from the nearest of them (see the class comment for which posts count then);
     * with none, a post beside one already manned comes last, so the archers spread out.
     */
    private static Map<UUID, GuardOrder> manPosts(Situation situation, List<Actor> guards, List<Threat> threats) {
        var posted = new TreeMap<UUID, GuardOrder>();
        var archers = new ArrayList<>(guards.stream().filter(guard -> situation.archers().contains(guard.id())).toList());
        var freePosts = new ArrayList<>(situation.posts().stream().sorted().distinct().toList());
        var manned = new ArrayList<Position>();
        while (!archers.isEmpty() && !freePosts.isEmpty()) {
            Actor bestArcher = null;
            Position bestPost = null;
            double bestCost = Double.MAX_VALUE;
            for (var archer : archers) {
                for (var post : freePosts) {
                    double cost = postCost(archer, post, threats, manned);
                    if (cost < bestCost) {
                        bestArcher = archer;
                        bestPost = post;
                        bestCost = cost;
                    }
                }
            }
            if (bestArcher == null) {
                break;
            }
            archers.remove(bestArcher);
            freePosts.remove(bestPost);
            manned.add(bestPost);
            posted.put(bestArcher.id(), new GuardOrder.Post(bestArcher.id(), bestPost));
        }
        return posted;
    }

    /** What it costs the archer to man the post, in blocks; {@link Double#MAX_VALUE} if the post is of no use now. */
    private static double postCost(Actor archer, Position post, List<Threat> threats, List<Position> manned) {
        double walk = Math.sqrt(archer.position().distanceSquared(post));
        if (threats.isEmpty()) {
            boolean crowded = manned.stream().anyMatch(other -> other.distanceSquared(post) < (long) POST_SPREAD * POST_SPREAD);
            return walk + (crowded ? CROWDED_POST : 0);
        }
        var nearest = threats.stream()
                .min(Comparator.comparingLong((Threat threat) -> threat.position().distanceSquared(post))
                        .thenComparing(Threat::id))
                .orElseThrow();
        double fromPost = Math.sqrt(nearest.position().distanceSquared(post));
        boolean onIt = archer.isWithin(post, ON_POST);
        if (fromPost > (onIt ? POST_KEEP : POST_COVER)
                || (!onIt && walk > Math.sqrt(archer.position().distanceSquared(nearest.position())))) {
            return Double.MAX_VALUE;
        }
        return walk + fromPost;
    }

    /**
     * Calm: every archer holds a post (the top of an archer tower, the walk of the wall) while
     * there is one free (RP.1, {@link #manPosts}); of the rest, the perimeter guards walk it one each way, the third the inner round; the others live
     * their vanilla life by day and, at night, take turns between the perimeter and resting: in the
     * bunks of a garrison if the village has one, else in the shelter nearest the rally point.
     */
    private static List<GuardOrder> calmWatch(Situation situation, List<Actor> guards, Rounds rounds) {
        var perimeter = roundRoute(situation);
        var inner = innerRoute(situation);
        var rest = situation.shelters().stream().sorted()
                .min(Comparator.comparingLong(shelter -> shelter.distanceSquared(situation.rally())))
                .orElse(situation.rally());
        long night = situation.now() / DAY_TICKS;
        // RP.1: the closest archer and free post pair up first, then the next closest, so an
        // archer standing by a tower keeps it.
        var posted = manPosts(situation, guards, List.of());
        var orders = new ArrayList<GuardOrder>(posted.values());
        var others = guards.stream().filter(guard -> !posted.containsKey(guard.id())).toList();
        var bunks = situation.bunks().stream().sorted().toList();
        int resting = 0;
        for (int i = 0; i < others.size(); i++) {
            var guard = others.get(i);
            if (i >= ROUND_GUARDS && situation.night() && (i + night) % 2 != 0) {
                // A garrison gives each resting guard a bunk of its own, in turn; with none, all rest in one shelter.
                orders.add(new GuardOrder.Rest(guard.id(), bunks.isEmpty() ? rest : bunks.get(resting++ % bunks.size())));
                continue;
            }
            orders.add(switch (i) {
                case 0 -> round(rounds, guard, perimeter, 1, situation.now());
                case 1 -> round(rounds, guard, perimeter, -1, situation.now());
                case 2 -> round(rounds, guard, inner, 1, situation.now());
                default -> !situation.night() ? new GuardOrder.Patrol(guard.id())
                        : round(rounds, guard, perimeter, 1, situation.now());
            });
        }
        return orders;
    }

    /** On to the next point of the round; a guard that found no way along it strolls a while instead ({@link Rounds}). */
    private static GuardOrder round(Rounds rounds, Actor guard, List<Position> route, int direction, long now) {
        return rounds.next(guard.id(), guard.position(), route, direction, now)
                .<GuardOrder>map(waypoint -> new GuardOrder.Round(guard.id(), waypoint))
                .orElseGet(() -> new GuardOrder.Patrol(guard.id()));
    }

    /** The perimeter round, or {@link #ROUND_POINTS} points on a ring {@link #ROUND_RADIUS} blocks around the rally point. */
    static List<Position> roundRoute(Situation situation) {
        return situation.perimeter().size() >= 3 ? situation.perimeter()
                : Routes.ring(situation.rally(), ROUND_RADIUS, ROUND_POINTS);
    }

    /** The inner round, or {@link #INNER_POINTS} points on a ring {@link #INNER_RADIUS} blocks around the rally point. */
    static List<Position> innerRoute(Situation situation) {
        return situation.inner().size() >= 3 ? situation.inner()
                : Routes.ring(situation.rally(), INNER_RADIUS, INNER_POINTS);
    }

    /** Distance to the rally point in steps of {@link #RESERVE_STEP} blocks: guards that close count as equally near. */
    private static long reserveDistance(Actor guard, Position rally) {
        return Math.round(Math.sqrt(guard.position().distanceSquared(rally)) / RESERVE_STEP);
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
        var taken = new LinkedHashMap<Object, Integer>(reserve);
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

    /** A threat near a villager's way to safety, and the point of that way nearest to it. */
    private record Cover(Threat threat, double[] onPath) {

        double distanceSquared() {
            double dx = threat.position().x() - onPath[0];
            double dz = threat.position().z() - onPath[1];
            return dx * dx + dz * dz;
        }

        /** On the path, {@link #COVER_OFFSET} blocks towards the threat (on the path if it stands on it). */
        Position standAt() {
            double dx = threat.position().x() - onPath[0];
            double dz = threat.position().z() - onPath[1];
            double length = Math.sqrt(dx * dx + dz * dz);
            double step = length == 0 ? 0 : Math.min(COVER_OFFSET, length) / length;
            return new Position((int) Math.round(onPath[0] + dx * step), threat.position().y(),
                    (int) Math.round(onPath[1] + dz * step));
        }
    }

    /** The point of the segment {@code from}–{@code to} nearest {@code point}, horizontally (x, z). */
    static double[] closestOnPath(Position from, Position to, Position point) {
        double sx = to.x() - from.x();
        double sz = to.z() - from.z();
        double lengthSquared = sx * sx + sz * sz;
        double t = lengthSquared == 0 ? 0
                : Math.clamp(((point.x() - from.x()) * sx + (point.z() - from.z()) * sz) / lengthSquared, 0, 1);
        return new double[] {from.x() + t * sx, from.z() + t * sz};
    }

    /** The situation as the guards see it, with the per-threat danger worked out once. */
    private final class Picture {

        private final Situation situation;
        private final List<Threat> threats;
        private final boolean alarm;
        private final List<Actor> exposed;
        /** Villagers whose way to safety a threat endangers, and where a guard should stand to cover it. */
        private final Map<UUID, Position> covers = new TreeMap<>();
        private final Map<UUID, Double> danger = new LinkedHashMap<>();
        private final List<Position> holdPoints;
        private final Map<UUID, Position> refuges;

        Picture(Situation situation, List<Threat> threats, boolean alarm, List<Position> holdPoints,
                Map<UUID, Position> refuges) {
            this.refuges = refuges;
            this.situation = situation;
            this.threats = threats;
            this.alarm = alarm;
            this.holdPoints = holdPoints;
            this.exposed = Actor.byId(situation.civilians()).stream()
                    .filter(civilian -> threats.stream().anyMatch(threat -> civilian.isWithin(threat.position(),
                            settings.dangerRadius())))
                    .toList();
            threats.forEach(threat -> danger.put(threat.id(), dangerOf(threat)));
            Actor.byId(situation.civilians()).forEach(civilian -> cover(civilian).ifPresent(at -> covers.put(civilian.id(), at)));
        }

        /**
         * Where to stand to cover the villager's way to its refuge (the rally point, if it has no order) from the threat nearest that
         * way, if one is within the danger radius of it: on the way, a step towards the threat.
         */
        private Optional<Position> cover(Actor civilian) {
            long reach = (long) settings.dangerRadius() * settings.dangerRadius();
            return threats.stream()
                    .map(threat -> new Cover(threat, closestOnPath(civilian.position(),
                            refuges.getOrDefault(civilian.id(), rally()), threat.position())))
                    .filter(candidate -> candidate.distanceSquared() <= reach)
                    .min(Comparator.comparingDouble(Cover::distanceSquared).thenComparing(candidate -> candidate.threat().id()))
                    .map(Cover::standAt);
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

        /** Covering each villager whose way to safety is endangered, standing between it and the threat. */
        private Stream<Option> escorts(Actor guard) {
            return covers.entrySet().stream().map(cover -> new Option(cover.getKey(), true,
                    ESCORT_WEIGHT * nearness(guard.position(), cover.getValue()),
                    new GuardOrder.Escort(guard.id(), cover.getKey(), cover.getValue())));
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
