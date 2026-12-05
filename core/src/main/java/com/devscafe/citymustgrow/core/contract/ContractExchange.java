package com.devscafe.citymustgrow.core.contract;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * One trade of a contract against the village's market (R1.19): atomic by construction. The batch is
 * cut down first to what the output can take, then the market settles it against the village's stock
 * and treasury. The returned {@link Deal} is exactly what the caller must take from the input and put
 * in the output, and it fits there: nothing is consumed without being delivered, and nothing is
 * delivered that the village did not have. When nothing fits, nothing happens.
 */
public final class ContractExchange {

    private ContractExchange() {
    }

    /**
     * @param inputHeld  emeralds in the input ({@link ContractMode#BUY}) or units of the good ({@link ContractMode#SELL})
     * @param outputRoom units of the good ({@link ContractMode#BUY}) or emeralds ({@link ContractMode#SELL}) the output can take
     * @param lot        most units one trade moves
     */
    public static Deal trade(MarketService market, Village village, TraderId owner, ContractMode mode, ResourceId good,
                             long inputHeld, long outputRoom, long lot) {
        if (good.equals(Market.CURRENCY)) {
            return Deal.refused(Deal.Status.NOT_TRADED_HERE, good);
        }
        if (inputHeld <= 0 || outputRoom <= 0 || lot <= 0) {
            return Deal.refused(Deal.Status.NOTHING_OFFERED, good);
        }
        return mode == ContractMode.BUY
                ? market.buy(village, owner, good, Math.min(lot, outputRoom), inputHeld)
                : sell(market, village, owner, good, Math.min(lot, inputHeld), outputRoom);
    }

    /** Sells as many units as the input holds and the market's payment for them fits in the output. */
    private static Deal sell(MarketService market, Village village, TraderId owner, ResourceId good, long offered, long room) {
        long units = offered;
        while (units > 0) {
            var quote = market.quote(village, owner, good, units);
            if (quote.isEmpty()) {
                return Deal.refused(Deal.Status.NOT_TRADED_HERE, good);
            }
            if (quote.get().sellValue() <= room) {
                return market.sell(village, owner, good, units);
            }
            units /= 2;
        }
        return Deal.refused(Deal.Status.NOTHING_OFFERED, good);
    }
}
