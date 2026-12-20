package com.devscafe.citymustgrow.core.formation;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The orders standing for one player's troops: a {@link Stance} for each class.
 *
 * @param stances one for each {@link TroopClass}
 */
public record Formations(Map<TroopClass, Stance> stances) {

    /** Before any order: every class as {@link Stance#DEFAULT}. */
    public static final Formations NEW = new Formations(Arrays.stream(TroopClass.values())
            .collect(Collectors.toMap(Function.identity(), troopClass -> Stance.DEFAULT, (a, b) -> a, () -> new EnumMap<>(TroopClass.class))));

    public Formations {
        if (stances.size() != TroopClass.values().length) {
            throw new IllegalArgumentException("a stance for each class of troops: " + stances);
        }
        stances = java.util.Collections.unmodifiableMap(new EnumMap<>(stances));
    }

    public Stance of(TroopClass troopClass) {
        return stances.get(troopClass);
    }

    /** These orders after {@code order} is given to {@code group} by a player on {@code ground}. */
    public Formations order(Group group, Order order, Ground ground) {
        var next = new EnumMap<TroopClass, Stance>(TroopClass.class);
        stances.forEach((troopClass, stance) -> next.put(troopClass, group.includes(troopClass) ? order.apply(stance, ground) : stance));
        return new Formations(next);
    }
}
