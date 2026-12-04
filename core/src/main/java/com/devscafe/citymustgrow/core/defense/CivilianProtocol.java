package com.devscafe.citymustgrow.core.defense;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * What villagers do about danger. Under alarm (bell or raid) every villager takes refuge: in the
 * nearest safe {@link Refuges refuge} (a built house or the rally point, where the guards hold).
 * Otherwise only villagers with a hostile close by react: they run to the nearest safe refuge, or
 * straight away from the hostile when no refuge is safe. Everyone else goes on with their lives.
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
            // Under alarm the rally point is where the guards are: better than nowhere even if overrun.
            return civilians.stream()
                    .<CivilianOrder>map(civilian -> new CivilianOrder.Shelter(civilian.id(),
                            Refuges.nearestSafe(civilian, situation, settings.dangerRadius()).orElse(situation.rally())))
                    .toList();
        }
        return civilians.stream()
                .flatMap(civilian -> nearestDanger(civilian, situation.hostiles())
                        .<CivilianOrder>map(danger -> Refuges.nearestSafe(civilian, situation, settings.dangerRadius())
                                .<CivilianOrder>map(refuge -> new CivilianOrder.Shelter(civilian.id(), refuge))
                                .orElseGet(() -> new CivilianOrder.FleeFrom(civilian.id(), danger.position())))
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
