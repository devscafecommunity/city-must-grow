package com.devscafe.citymustgrow.core.defense;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * What villagers do about danger. Under alarm (bell or raid) every villager gathers at the rally
 * point, where the guards hold. Otherwise only villagers with a hostile close by react: they run
 * to the rally point, or straight away from the hostile when the rally point itself is overrun.
 * Everyone else goes on with their lives.
 */
public final class CivilianProtocol {

    private final DefenseSettings settings;

    public CivilianProtocol(DefenseSettings settings) {
        this.settings = settings;
    }

    /** Orders for the villagers that must act, by id. */
    public List<CivilianOrder> orders(Situation situation, boolean alarm) {
        var civilians = Actor.byId(situation.civilians());
        if (alarm) {
            return civilians.stream()
                    .<CivilianOrder>map(civilian -> new CivilianOrder.Shelter(civilian.id(), situation.rally()))
                    .toList();
        }
        boolean rallyOverrun = situation.hostiles().stream()
                .anyMatch(hostile -> hostile.isWithin(situation.rally(), settings.dangerRadius()));
        return civilians.stream()
                .flatMap(civilian -> nearestDanger(civilian, situation.hostiles())
                        .<CivilianOrder>map(danger -> rallyOverrun
                                ? new CivilianOrder.FleeFrom(civilian.id(), danger.position())
                                : new CivilianOrder.Shelter(civilian.id(), situation.rally()))
                        .stream())
                .toList();
    }

    private Optional<Actor> nearestDanger(Actor civilian, List<Actor> hostiles) {
        return hostiles.stream()
                .filter(hostile -> hostile.isWithin(civilian.position(), settings.dangerRadius()))
                .min(Comparator.comparingLong((Actor hostile) -> hostile.position().distanceSquared(civilian.position()))
                        .thenComparing(Actor::id));
    }
}
