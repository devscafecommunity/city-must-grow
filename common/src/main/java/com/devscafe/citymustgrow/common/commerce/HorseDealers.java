package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * The horse dealers of the villages' stables (decision comercios §2), whose stall
 * ({@link HorseStall}) opens on a use ({@link Stalls}). What each has sold today is kept here, so a horse is
 * bought once a day; a restart forgets it (the day's horses come back, at their prices).
 */
public final class HorseDealers {

    /** Today's horses each dealer has sold: by dealer, the day and the horses' indices. */
    private record Sold(long day, Set<Integer> lots) {
    }

    private static final Map<UUID, Sold> SOLD = new HashMap<>();

    private HorseDealers() {
    }

    /** Whether {@code actor} is a horse dealer: one of the people, working at a saddle rack. */
    public static boolean isDealer(Actor actor) {
        return actor.townsfolk() && actor.isAlive() && !actor.child()
                && OwnProfession.of(actor.getVillagerData().profession()).filter(OwnProfession.HORSE_DEALER::equals).isPresent();
    }

    /** The dealer's stall as {@code buyer} sees it now (tests read its offers). */
    public static HorseStall stall(Actor dealer, ServerPlayer buyer) {
        long day = buyer.level().getGameTime() / GameTime.TICKS_PER_DAY;
        var id = dealer.getUUID();
        return new HorseStall(dealer, buyer, seed(id), day, sold(id, day), lot -> sell(id, day, lot));
    }

    /** Each dealer draws their horses from a seed of their own. */
    static long seed(UUID dealer) {
        return dealer.getMostSignificantBits() ^ Long.rotateLeft(dealer.getLeastSignificantBits(), 17);
    }

    private static synchronized Set<Integer> sold(UUID dealer, long day) {
        return Optional.ofNullable(SOLD.get(dealer)).filter(sold -> sold.day() == day).map(sold -> Set.copyOf(sold.lots()))
                .orElse(Set.of());
    }

    private static synchronized void sell(UUID dealer, long day, int lot) {
        var sold = SOLD.get(dealer);
        if (sold == null || sold.day() != day) {
            sold = new Sold(day, new TreeSet<>());
            SOLD.put(dealer, sold);
        }
        sold.lots().add(lot);
    }
}
