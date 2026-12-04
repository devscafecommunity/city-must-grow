package com.devscafe.citymustgrow.core.defense;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Outcome of one round of warnings.
 *
 * @param alertedCivilians villagers who saw a hostile or were warned by a neighbour
 * @param alertedGuards    guards the warning reached
 * @param reported         hostiles whose news reached a guard, by id
 */
public record Alert(Set<UUID> alertedCivilians, Set<UUID> alertedGuards, List<Actor> reported) {
}
