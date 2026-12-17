package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What villagers do about danger: they hide in the village's houses ({@link Refuges}).
 *
 * <p>A villager already inside a house thinks twice before leaving it. With hostiles round that
 * house it stays in, alarm or not: the door between them is worth more than a run across the
 * village. With the way clear it stays in too, unless the alarm (bell or raid) is on: then it
 * makes for the keep, the houses at the heart of the village, like everyone else.
 *
 * <p>A villager out of doors runs for the keep when the alarm is on, when a hostile is close, or
 * when it heard the warning (passed from villager to villager, {@link AlertNetwork}); with no safe
 * house anywhere it runs straight away from the hostile. Everyone else goes on with their lives.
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
        return Actor.byId(situation.civilians()).stream()
                .flatMap(civilian -> order(civilian, situation, alarm, warned.contains(civilian.id())).stream())
                .toList();
    }

    private Optional<CivilianOrder> order(Actor civilian, Situation situation, boolean alarm, boolean warned) {
        var danger = nearestDanger(civilian, situation.hostiles());
        var home = Optional.ofNullable(situation.indoors().get(civilian.id()));
        if (home.isPresent()) {
            boolean besieged = !Refuges.safe(home.get(), situation.hostiles(), settings.dangerRadius());
            boolean inTheKeep = Refuges.keep(situation).contains(home.get());
            if (besieged || !alarm || inTheKeep) {
                boolean troubled = besieged || alarm || warned || danger.isPresent();
                return troubled ? Optional.of(new CivilianOrder.Shelter(civilian.id(), home.get())) : Optional.empty();
            }
        }
        if (!alarm && danger.isEmpty() && !warned) {
            return Optional.empty();
        }
        var refuge = Refuges.safeFor(civilian, situation, settings.dangerRadius());
        if (refuge.isPresent()) {
            return Optional.of(new CivilianOrder.Shelter(civilian.id(), refuge.get()));
        }
        if (danger.isPresent()) {
            return Optional.of(new CivilianOrder.FleeFrom(civilian.id(), danger.get().position()));
        }
        // Under alarm with nowhere safe, the heart of the village is where the guards are: better than nowhere.
        return alarm ? Optional.of(new CivilianOrder.Shelter(civilian.id(), heart(situation))) : Optional.empty();
    }

    private static Position heart(Situation situation) {
        return Refuges.of(situation).getFirst();
    }

    private Optional<Actor> nearestDanger(Actor civilian, List<Actor> hostiles) {
        return hostiles.stream()
                .filter(hostile -> hostile.isWithin(civilian.position(), settings.dangerRadius()))
                .min(Comparator.comparingLong((Actor hostile) -> hostile.position().distanceSquared(civilian.position()))
                        .thenComparing(Actor::id));
    }
}
