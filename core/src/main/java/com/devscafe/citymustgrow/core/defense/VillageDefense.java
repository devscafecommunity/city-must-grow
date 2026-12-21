package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The defense of one village, step by step: warnings spread ({@link AlertNetwork}), the village
 * remembers what its guards heard of ({@link ThreatMap}), the guards decide ({@link GuardTactics})
 * and the villagers react ({@link CivilianProtocol}). A raid, or the bell, sounds the alarm: for a
 * while every villager hides in the houses at the heart of the village ({@link Refuges}) and the
 * guards hold them. Calm guards walk their {@link Rounds}; a threat no guard finds a way to is
 * left alone a while ({@link Pursuit}), and so is a post an archer finds no way up to.
 *
 * <p>Pure and deterministic: the adapter feeds a {@link Situation} and carries out the orders.
 */
public final class VillageDefense {

    private final DefenseSettings settings;
    private final AlertNetwork network;
    private final ThreatMap threats;
    private final GuardTactics tactics;
    private final CivilianProtocol civilians;
    private final Squad squad = new Squad();
    private final GuardCommitment commitment = new GuardCommitment(GuardCommitment.DEFAULT_MIN_TICKS);
    private final Rounds rounds = new Rounds();
    private final Pursuit pursuit = new Pursuit();
    /** Villagers sent to a refuge keep going there this long after the danger is out of sight (10 s). */
    static final long SHELTER_HOLD_TICKS = 200;
    /** Last refuge order per villager and until when it holds: no turning back halfway (R3.10). */
    private final Map<UUID, CivilianOrder.Shelter> sheltering = new LinkedHashMap<>();
    private final Map<UUID, Long> shelterUntil = new LinkedHashMap<>();
    /** Those that walk the rounds besides the guards (the spotter). */
    private final Set<UUID> roundWalkers = new TreeSet<>();
    /** An archer that has not come a block nearer its post in this long has no way up to it (20 s). */
    static final long POST_PATIENCE_TICKS = 400;
    /** A post nobody found a way up to is left out this long (two minutes). */
    static final long POST_GIVEN_UP_TICKS = 2_400;
    /** An archer this close to its post is on it. */
    private static final int ON_POST = 2;
    private final Progress climbing = new Progress();
    private final Map<Position, Long> postsGivenUp = new LinkedHashMap<>();
    private boolean alarmSounded;
    private long alarmUntil;

    public VillageDefense(DefenseSettings settings) {
        this.settings = settings;
        this.network = new AlertNetwork(settings);
        this.threats = new ThreatMap(settings.threatMemoryTicks());
        this.tactics = new GuardTactics(settings);
        this.civilians = new CivilianProtocol(settings);
    }

    public Orders step(Situation seen) {
        return step(seen, List.of());
    }

    /**
     * As {@link #step(Situation)}, with {@code gates} the village's wall gateways: each gets a
     * sentinel ({@link GateDuty}), so an opening left for its people is never left unwatched.
     */
    public Orders step(Situation seen, List<Position> gates) {
        if (seen.raid()) {
            soundAlarm(seen.now());
        }
        postsGivenUp.values().removeIf(until -> until <= seen.now() || until > seen.now() + POST_GIVEN_UP_TICKS);
        var situation = postsGivenUp.isEmpty() ? seen
                : seen.withPosts(seen.posts().stream().filter(post -> !postsGivenUp.containsKey(post)).toList());
        var hostiles = nearestHostiles(situation);
        var alert = network.propagate(situation.civilians(), situation.guards(), hostiles, situation.watchtowers());
        threats.update(hostiles, alert.reported(), situation.now());
        boolean alarm = alarmed(situation.now());
        var civilianOrders = keepSheltering(situation,
                civilians.orders(situation, alarm, alert.alertedCivilians()), alarm);
        var chased = pursuit.within(withinLeash(situation, threats.known()), situation.now());
        var refuges = new TreeMap<UUID, Position>();
        civilianOrders.forEach(order -> {
            if (order instanceof CivilianOrder.Shelter shelter) {
                refuges.put(shelter.civilian(), shelter.rally());
            }
        });
        var walkers = new TreeSet<UUID>();
        situation.guards().forEach(guard -> walkers.add(guard.id()));
        walkers.addAll(roundWalkers);
        rounds.keepOnly(walkers);
        var guardOrders = calledBack(situation, commitment.apply(situation.now(), GateDuty.apply(tactics.plan(situation, chased, alarm,
                squad, Refuges.holdPoints(situation, civilianOrders), rounds, refuges), situation.guards(), gates), situation, chased));
        pursuit.follow(guardOrders, situation, situation.now());
        followToPosts(guardOrders, situation);
        return new Orders(guardOrders, civilianOrders);
    }

    /** Notes how every archer sent to a post is doing; a post one of them finds no way up to is left out a while. */
    private void followToPosts(List<GuardOrder> orders, Situation situation) {
        var guards = new LinkedHashMap<UUID, Actor>();
        situation.guards().forEach(guard -> guards.put(guard.id(), guard));
        climbing.keepOnly(guards.keySet());
        for (var order : orders) {
            var guard = guards.get(order.guard());
            if (!(order instanceof GuardOrder.Post post) || guard == null || guard.isWithin(post.at(), ON_POST)) {
                climbing.forget(order.guard());
                continue;
            }
            double distance = Math.sqrt(guard.position().distanceSquared(post.at()));
            if (climbing.stalled(guard.id(), post.at(), distance, situation.now(), POST_PATIENCE_TICKS)) {
                postsGivenUp.put(post.at(), situation.now() + POST_GIVEN_UP_TICKS);
                climbing.forget(guard.id());
            }
        }
    }

    /** The posts no archer is sent to right now: one of them found no way up. */
    public Set<Position> postsOutOfReach() {
        return Set.copyOf(postsGivenUp.keySet());
    }

    /**
     * The next point of {@code route} for someone who walks the village's rounds without being one
     * of its guards (its spotter): it shares what the guards found out about the route, the points
     * nobody has a way to. Empty: a break from the round.
     */
    public Optional<Position> round(UUID walker, Position here, List<Position> route, int direction, long now) {
        roundWalkers.add(walker);
        return rounds.next(walker, here, route, direction, now);
    }

    /** The points of the rounds nobody found a way to lately, left out of them for now. */
    public List<Position> blockedWaypoints() {
        return rounds.avoided();
    }

    /** The known threats no guard is sent after right now: one of them found no way to it. */
    public Set<UUID> outOfReach() {
        return pursuit.givenUp();
    }

    /** A guard already beyond the leash is called back to the rally point whatever it was doing (R3.4). */
    private List<GuardOrder> calledBack(Situation situation, List<GuardOrder> orders) {
        long leash = (long) settings.limits().leashRadius() * settings.limits().leashRadius();
        var strayed = new LinkedHashSet<UUID>();
        situation.guards().stream()
                .filter(guard -> guard.position().distanceSquared(situation.rally()) > leash)
                .forEach(guard -> strayed.add(guard.id()));
        if (strayed.isEmpty()) {
            return orders;
        }
        var back = new ArrayList<GuardOrder>();
        for (var order : orders) {
            back.add(strayed.remove(order.guard()) ? new GuardOrder.HoldRally(order.guard(), situation.rally()) : order);
        }
        strayed.stream().sorted().forEach(id -> back.add(new GuardOrder.HoldRally(id, situation.rally())));
        back.sort(Comparator.comparing(GuardOrder::guard));
        return back;
    }

    /** At most {@code maxHostiles} hostiles, the nearest to the rally point first (R3.16). */
    private List<Actor> nearestHostiles(Situation situation) {
        int max = settings.limits().maxHostiles();
        if (situation.hostiles().size() <= max) {
            return situation.hostiles();
        }
        return situation.hostiles().stream()
                .sorted(Comparator.comparingLong((Actor hostile) -> hostile.position().distanceSquared(situation.rally()))
                        .thenComparing(Actor::id))
                .limit(max)
                .toList();
    }

    /** Threats the guards may go after: none beyond the leash, so they stay with the villagers (R3.4). */
    private List<Threat> withinLeash(Situation situation, List<Threat> known) {
        long leash = (long) settings.limits().leashRadius() * settings.limits().leashRadius();
        return known.stream().filter(threat -> threat.position().distanceSquared(situation.rally()) <= leash).toList();
    }

    /**
     * Fresh orders win; a villager without one but still within its refuge hold keeps walking there,
     * so leaving the danger radius halfway does not send it back to its life outside. Only danger
     * holds: the alarm already sends everyone, and when it ends everyone is free at once.
     */
    private List<CivilianOrder> keepSheltering(Situation situation, List<CivilianOrder> fresh, boolean alarm) {
        if (alarm) {
            sheltering.clear();
            shelterUntil.clear();
            return fresh;
        }
        long now = situation.now();
        var orders = new ArrayList<>(fresh);
        var ordered = new LinkedHashSet<UUID>();
        for (var order : fresh) {
            ordered.add(order.civilian());
            if (order instanceof CivilianOrder.Shelter shelter) {
                sheltering.put(shelter.civilian(), shelter);
                shelterUntil.put(shelter.civilian(), now + SHELTER_HOLD_TICKS);
            } else {
                sheltering.remove(order.civilian());
                shelterUntil.remove(order.civilian());
            }
        }
        var present = new LinkedHashSet<UUID>();
        situation.civilians().forEach(civilian -> present.add(civilian.id()));
        shelterUntil.entrySet().removeIf(hold -> hold.getValue() < now || !present.contains(hold.getKey()));
        sheltering.keySet().retainAll(shelterUntil.keySet());
        sheltering.values().stream()
                .filter(shelter -> !ordered.contains(shelter.civilian()))
                .sorted(Comparator.comparing(CivilianOrder::civilian))
                .forEach(orders::add);
        return orders;
    }

    /** Starts (or prolongs) the alarm from {@code now}. */
    public void soundAlarm(long now) {
        alarmUntil = alarmSounded ? Math.max(alarmUntil, now + settings.alarmTicks()) : now + settings.alarmTicks();
        alarmSounded = true;
    }

    public boolean alarmed(long now) {
        return alarmSounded && now <= alarmUntil;
    }

    /** Why a guard does what it does now (the last step), for {@code debug ai why}. */
    public Optional<String> why(UUID guard) {
        return commitment.why(guard);
    }

    public List<Threat> threats() {
        return threats.known();
    }

    public Squad.Phase squadPhase() {
        return squad.phase();
    }
}
