package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * The goods one village sends another in a day: the sender's surplus that covers the receiver's
 * shortfall, food first (most nutritious first), then materials, up to the caravan's capacity.
 *
 * <p>Food is sent in whole items without ever cutting into the sender's reserve, so the last item
 * may overshoot the receiver's shortfall by less than one item's worth.
 */
public final class TradeAgreement {

    private TradeAgreement() {
    }

    /** Pure: reads both villages and returns the goods; moving them is the caller's job. */
    public static NavigableMap<ResourceId, Long> offer(Village from, Village to, Map<ResourceId, Long> incoming,
                                                       TradeNeeds needs, long capacity) {
        var goods = new TreeMap<ResourceId, Long>();
        long room = capacity;
        long surplus = needs.foodSurplus(from);
        long shortfall = needs.foodShortfall(to, incoming);
        for (var food : needs.foodsByValue()) {
            int value = needs.nutrition(food);
            long count = min(from.stockpile().amount(food), surplus / value, ceilDiv(shortfall, value), room);
            room -= put(goods, food, count);
            surplus -= count * value;
            shortfall = Math.max(0, shortfall - count * value);
        }
        for (var material : needs.materials()) {
            long count = Math.min(room, Math.min(needs.materialSurplus(from, material), needs.materialShortfall(to, material, incoming)));
            room -= put(goods, material, count);
        }
        return goods;
    }

    private static long put(TreeMap<ResourceId, Long> goods, ResourceId good, long count) {
        if (count > 0) {
            goods.put(good, count);
        }
        return Math.max(0, count);
    }

    private static long min(long a, long b, long c, long d) {
        return Math.min(Math.min(a, b), Math.min(c, d));
    }

    private static long ceilDiv(long dividend, long divisor) {
        return (dividend + divisor - 1) / divisor;
    }
}
