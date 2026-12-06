package com.devscafe.citymustgrow.core.defense;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The defense of one village, step by step: warnings spread ({@link AlertNetwork}), the village
 * remembers what its guards heard of ({@link ThreatMap}), the guards decide ({@link GuardTactics})
 * and the villagers react ({@link CivilianProtocol}). A raid, or the bell, sounds the alarm: for a
 * while every villager gathers at the rally point and the guards hold it.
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
    /** Villagers sent to a refuge keep going there this long after the danger is out of sight (10 s). */
    static final long SHELTER_HOLD_TICKS = 200;
    /** Last refuge order per villager and until when it holds: no turning back halfway (R3.10). */
    private final Map<UUID, CivilianOrder.Shelter> sheltering = new LinkedHashMap<>();
    private final Map<UUID, Long> shelterUntil = new LinkedHashMap<>();
    private boolean alarmSounded;
    private long alarmUntil;

    public VillageDefense(DefenseSettings settings) {
        this.settings = settings;
        this.network = new AlertNetwork(settings);
        this.threats = new ThreatMap(settings.threatMemoryTicks());
        this.tactics = new GuardTactics(settings);
        this.civilians = new CivilianProtocol(settings);
    }

    public Orders step(Situation situation) {
        if (situation.raid()) {
            soundAlarm(situation.now());
        }
        var hostiles = nearestHostiles(situation);
        var alert = network.propagate(situation.civilians(), situation.guards(), hostiles, situation.watchtowers());
        threats.update(hostiles, alert.reported(), situation.now());
        boolean alarm = alarmed(situation.now());
        var civilianOrders = keepSheltering(situation,
                civilians.orders(situation, alarm, alert.alertedCivilians()), alarm);
        var chased = withinLeash(situation, threats.known());
        var guardOrders = commitment.apply(situation.now(), tactics.plan(situation, chased, alarm, squad,
                Refuges.holdPoints(situation, civilianOrders)), situation, chased);
        return new Orders(calledBack(situation, guardOrders), civilianOrders);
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
    public java.util.Optional<String> why(UUID guard) {
        return commitment.why(guard);
    }

    public List<Threat> threats() {
        return threats.known();
    }

    public Squad.Phase squadPhase() {
        return squad.phase();
    }
}
