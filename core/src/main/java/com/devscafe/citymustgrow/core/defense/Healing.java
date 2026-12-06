package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The village cleric (R3.17-R3.19, R3.21): who it heals, when and at what cost. Pure and
 * deterministic: the adapter reads the wounded and the threats, asks {@link #decide} and carries the
 * answer out with vanilla effects and particles.
 *
 * <p>Rules: the wounded are served worst first, guards before villagers; nobody is healed with a
 * threat within {@code safeRadius} of them; under alarm the cleric never leaves the rally point and
 * only heals who is within reach of it there; every heal costs {@code cost} from the stock and waits
 * {@code cooldownTicks}; without the material it does nothing and the village notes the lack.
 *
 * @param range         how close the cleric stands to heal
 * @param cooldownTicks wait between two heals
 * @param safeRadius    a wounded one with a threat this close is not approached
 * @param below         only those under this percentage of health are healed
 * @param cost          what one heal takes from the stock (an empty list is free)
 */
public record Healing(int range, long cooldownTicks, int safeRadius, int below, List<Cost> cost) {

    /** A potion ingredient the cleric uses up. */
    public record Cost(ResourceId item, long amount) {
    }

    public static final ResourceId GLISTERING_MELON = ResourceId.parse("glistering_melon_slice");

    /** Who can be healed. */
    public enum Kind { GUARD, CIVILIAN }

    /** Someone hurt: health as a percentage of the maximum. */
    public record Wounded(UUID id, Position position, int healthPercent, Kind kind) {
    }

    /** What the cleric does now, and why when it does nothing. */
    public sealed interface Order {
        /** Heal {@code target}: the cleric is within range. */
        record Heal(UUID target) implements Order {
        }

        /** Walk to {@code at}: towards someone to heal, or the rally point. */
        record Go(Position at, UUID target) implements Order {
        }

        /** Stay where it is. */
        record Rest(Reason reason) implements Order {
        }
    }

    public enum Reason { NOBODY_HURT, COOLDOWN, UNSAFE, NO_MATERIAL, ALARM_HOLD }

    public Healing {
        cost = List.copyOf(cost);
        if (range < 1 || cooldownTicks < 0 || safeRadius < 0 || below < 1 || below > 100) {
            throw new IllegalArgumentException("invalid healing settings");
        }
    }

    public static Healing defaults() {
        return new Healing(4, 60, 10, 90, List.of(new Cost(GLISTERING_MELON, 1)));
    }

    /**
     * @param cleric       where the cleric stands
     * @param wounded      everyone hurt in the village
     * @param threats      positions of the known threats
     * @param alarm        whether the alarm is on
     * @param rally        the rally point
     * @param cooldownLeft ticks until the cleric may heal again
     * @param stocked      whether the stock holds the material of one heal
     */
    public Order decide(Position cleric, List<Wounded> wounded, List<Position> threats, boolean alarm, Position rally,
                        long cooldownLeft, boolean stocked) {
        long reach = (long) range * range;
        if (alarm && cleric.distanceSquared(rally) > reach) {
            return new Order.Go(rally, new UUID(0, 0));
        }
        var candidates = wounded.stream()
                .filter(one -> one.healthPercent() < below)
                .filter(one -> !alarm || one.position().distanceSquared(rally) <= reach + reach)
                .sorted(Comparator.comparingInt(Wounded::healthPercent)
                        .thenComparing(one -> one.kind() != Kind.GUARD)
                        .thenComparing(Wounded::id))
                .toList();
        if (candidates.isEmpty()) {
            return new Order.Rest(alarm && !wounded.isEmpty() ? Reason.ALARM_HOLD : Reason.NOBODY_HURT);
        }
        var safe = candidates.stream().filter(one -> isSafe(one, threats)).findFirst();
        if (safe.isEmpty()) {
            return new Order.Rest(Reason.UNSAFE);
        }
        if (!stocked) {
            return new Order.Rest(Reason.NO_MATERIAL);
        }
        if (cooldownLeft > 0) {
            return new Order.Rest(Reason.COOLDOWN);
        }
        var target = safe.get();
        if (cleric.distanceSquared(target.position()) <= reach) {
            return new Order.Heal(target.id());
        }
        return alarm ? new Order.Rest(Reason.ALARM_HOLD) : new Order.Go(target.position(), target.id());
    }

    private boolean isSafe(Wounded one, List<Position> threats) {
        long radius = (long) safeRadius * safeRadius;
        return threats.stream().noneMatch(threat -> threat.distanceSquared(one.position()) <= radius);
    }

    /** Takes the cost of one heal from the stock if all of it is there; false (and nothing taken) otherwise. */
    public boolean charge(Stockpile stock) {
        if (!canPay(stock)) {
            return false;
        }
        cost.forEach(price -> stock.tryWithdraw(price.item(), price.amount()));
        return true;
    }

    public boolean canPay(Stockpile stock) {
        return cost.stream().allMatch(price -> stock.amount(price.item()) >= price.amount());
    }

    /** The first ingredient the stock lacks, for the village's note of what it needs. */
    public Optional<ResourceId> missing(Stockpile stock) {
        return cost.stream().filter(price -> stock.amount(price.item()) < price.amount()).map(Cost::item).findFirst();
    }
}
