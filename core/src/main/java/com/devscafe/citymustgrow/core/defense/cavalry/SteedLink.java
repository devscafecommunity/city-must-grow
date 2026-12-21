package com.devscafe.citymustgrow.core.defense.cavalry;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Beast;
import com.devscafe.citymustgrow.core.defense.troop.Upgrades;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * What a mounted troop keeps of its horse (decision arvores-de-tropas §11): which one it is (the
 * horse's own owner is the troop: the link is kept both ways), where it was last seen, when it was
 * lost, and when it last got on or off.
 *
 * <p>A horse not seen is never taken for lost: only one missing from where it was last seen, with
 * that part of the world loaded, is (the adapter tells). So a reload never makes a second horse.
 * A lost horse is replaced by the village {@link #REPLACE_AFTER} later, paid from its stock
 * ({@link #REPLACEMENT}, all or nothing like a promotion); a village that cannot pay tries a day later.
 *
 * @param steed     its horse, if it has one
 * @param lastSeen  where it last saw it
 * @param lostAt    when it lost its horse, while it has none
 * @param changedAt when it last got on or off, or got a horse
 */
public record SteedLink(Optional<UUID> steed, Optional<Position> lastSeen, OptionalLong lostAt, long changedAt) {

    /** Seconds between getting off and on again (in ticks): no hopping up and down at a door. */
    public static final long SETTLE_TICKS = 60;
    /** A lost horse is replaced one day later. */
    public static final long REPLACE_AFTER = 24_000;
    /** What the village pays for a new horse, harnessed as the troop rides it: what every village is founded with. */
    public static final List<Price> REPLACEMENT = List.of(new Price(ResourceId.parse("minecraft:emerald"), 3),
            new Price(ResourceId.parse("minecraft:wheat"), 16));

    /** No horse, long settled. */
    public static final SteedLink NONE = new SteedLink(Optional.empty(), Optional.empty(), OptionalLong.empty(),
            Long.MIN_VALUE / 2);

    /** {@code horse}, seen at {@code at}, is its now. */
    public SteedLink given(UUID horse, Position at, long now) {
        return new SteedLink(Optional.of(horse), Optional.of(at), OptionalLong.empty(), now);
    }

    /** It saw its horse at {@code at}. */
    public SteedLink seen(Position at) {
        return new SteedLink(steed, Optional.of(at), lostAt, changedAt);
    }

    /** It got on or off. */
    public SteedLink changed(long now) {
        return new SteedLink(steed, lastSeen, lostAt, now);
    }

    /** Its horse died or is gone: forgotten, lost since {@code now} (or since it was first lost). */
    public SteedLink lost(long now) {
        return new SteedLink(Optional.empty(), Optional.empty(), OptionalLong.of(lostAt.orElse(now)), changedAt);
    }

    /** Its village could not pay for a new one: it asks again {@link #REPLACE_AFTER} after {@code now}. */
    public SteedLink retry(long now) {
        return new SteedLink(steed, lastSeen, OptionalLong.of(now), changedAt);
    }

    /** Its horse went back to the stables: nothing kept. */
    public SteedLink released() {
        return NONE;
    }

    public boolean is(UUID horse) {
        return steed.filter(horse::equals).isPresent();
    }

    public boolean settled(long now) {
        return now - changedAt >= SETTLE_TICKS;
    }

    public boolean replacementDue(long now) {
        return lostAt.isPresent() && now - lostAt.getAsLong() >= REPLACE_AFTER;
    }

    /**
     * Where its horse is: none if it never had one, lost if lost, else as {@code sighting} found it
     * (nothing: not loaded, so unseen).
     */
    public Beast beast(Optional<Beast> sighting) {
        if (lostAt.isPresent()) {
            return Beast.LOST;
        }
        return steed.isEmpty() ? Beast.NONE : sighting.orElse(Beast.UNSEEN);
    }

    /** The village pays for a new horse from {@code stock}: all of it, or nothing. Whether it did. */
    public static boolean payForReplacement(Stockpile stock) {
        return Upgrades.pay(stock, REPLACEMENT);
    }
}
