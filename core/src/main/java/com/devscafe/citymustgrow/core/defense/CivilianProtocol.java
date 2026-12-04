package com.devscafe.citymustgrow.core.defense;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * What villagers do about danger. Under alarm (bell or raid) every villager takes refuge: in the
 * nearest safe {@link Refuges refuge} (a built house or the rally point, where the guards hold).
 * Otherwise villagers with a hostile close by, and those who heard the warning (passed from
 * villager to villager, {@link AlertNetwork}), react: they run to the nearest safe refuge, or
 * straight away from the hostile when none is safe. Everyone else goes on with their lives.
 */
public final class CivilianProtocol {

    private final DefenseSettings settings;

    public CivilianProtocol(DefenseSettings settings) {
        this.settings = settings;
    }

    /** Orders for the villagers that must act, by id; nobody heard a warning. */
    public List<CivilianOrder> orders(Situation situation, boolean alarm) {
        return orders(situation, alarm, Set.of());
    }

    /** Orders for the villagers that must act, by id; {@code warned} heard of a hostile and take refuge too. */
    public List<CivilianOrder> orders(Situation situation, boolean alarm, Set<UUID> warned) {
        var civilians = Actor.byId(situation.civilians());
        if (alarm) {
            // Under alarm the rally point is where the guards are: better than nowhere even if overrun.
            return civilians.stream()
                    .<CivilianOrder>map(civilian -> new CivilianOrder.Shelter(civilian.id(),
                            Refuges.nearestSafe(civilian, situation, settings.dangerRadius()).orElse(situation.rally())))
                    .toList();
        }
        return civilians.stream()
                .flatMap(civilian -> {
                    var danger = nearestDanger(civilian, situation.hostiles());
                    var refuge = Refuges.nearestSafe(civilian, situation, settings.dangerRadius());
                    if (danger.isPresent()) {
                        return Stream.of(refuge.<CivilianOrder>map(safe -> new CivilianOrder.Shelter(civilian.id(), safe))
                                .orElseGet(() -> new CivilianOrder.FleeFrom(civilian.id(), danger.get().position())));
                    }
                    return warned.contains(civilian.id())
                            ? refuge.<CivilianOrder>map(safe -> new CivilianOrder.Shelter(civilian.id(), safe)).stream()
                            : Stream.empty();
                })
                .toList();
    }

    private Optional<Actor> nearestDanger(Actor civilian, List<Actor> hostiles) {
        return hostiles.stream()
                .filter(hostile -> hostile.isWithin(civilian.position(), settings.dangerRadius()))
                .min(Comparator.comparingLong((Actor hostile) -> hostile.position().distanceSquared(civilian.position()))
                        .thenComparing(Actor::id));
    }
}
