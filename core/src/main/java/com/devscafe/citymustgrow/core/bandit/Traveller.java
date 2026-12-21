package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.core.power.Strength;
import com.devscafe.citymustgrow.core.power.Valuables;
import java.util.OptionalDouble;

/**
 * A player on the road as the encounter odds see them (decision bandidos-e-desvantagem §3).
 *
 * @param tick             the game tick now
 * @param day              the day of the world
 * @param playedDays       whole days the player has played
 * @param prey             whether they can be preyed on at all (not a spectator, not in creative, alive)
 * @param onVillageLand    whether they stand on a village's land
 * @param party            the strength of the player and those with them
 * @param valuables        what they carry
 * @param night            whether it is night
 * @param hutDistance      how far the nearest standing hideout is, if any
 * @param villageDistance  how far the nearest village's center is, if any
 * @param bandOut          whether a band of theirs is still about
 */
public record Traveller(long tick, long day, long playedDays, boolean prey, boolean onVillageLand, Strength party,
                        Valuables valuables, boolean night, OptionalDouble hutDistance, OptionalDouble villageDistance,
                        boolean bandOut) {
}
