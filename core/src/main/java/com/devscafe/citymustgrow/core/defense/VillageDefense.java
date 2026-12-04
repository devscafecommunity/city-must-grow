package com.devscafe.citymustgrow.core.defense;

import java.util.List;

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
        var alert = network.propagate(situation.civilians(), situation.guards(), situation.hostiles(),
                situation.watchtowers());
        threats.update(situation.hostiles(), alert.reported(), situation.now());
        boolean alarm = alarmed(situation.now());
        return new Orders(tactics.plan(situation, threats.known(), alarm, squad), civilians.orders(situation, alarm));
    }

    /** Starts (or prolongs) the alarm from {@code now}. */
    public void soundAlarm(long now) {
        alarmUntil = alarmSounded ? Math.max(alarmUntil, now + settings.alarmTicks()) : now + settings.alarmTicks();
        alarmSounded = true;
    }

    public boolean alarmed(long now) {
        return alarmSounded && now <= alarmUntil;
    }

    public List<Threat> threats() {
        return threats.known();
    }

    public Squad.Phase squadPhase() {
        return squad.phase();
    }
}
