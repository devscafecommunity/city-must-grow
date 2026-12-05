package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.network.Absorption;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;

/**
 * Absorption by the village market (R1.30): the village buys up to its target stock (a glut is
 * never bought into) and as far as its treasury goes, at the market's sale price.
 */
public final class MarketAbsorption implements Absorption {

    private final Market market;

    public MarketAbsorption(Market market) {
        this.market = Objects.requireNonNull(market, "market");
    }

    @Override
    public boolean priced(ResourceId good) {
        return market.prices().find(good).isPresent();
    }

    @Override
    public Outcome offer(Village buyer, ResourceId good, long lot) {
        var priced = market.prices().find(good);
        if (priced.isEmpty() || lot <= 0) {
            return Outcome.NOTHING;
        }
        var curve = priced.get().curve(buyer.population());
        long stock = buyer.stockpile().amount(good);
        long room = Math.max(0, curve.target() - stock);
        long treasury = buyer.stockpile().amount(Market.CURRENCY);
        long units = market.sellable(curve, stock, Math.min(lot, room), treasury, 0);
        return units == 0 ? Outcome.NOTHING : new Outcome(units, market.saleValue(curve, stock, units, 0));
    }

    @Override
    public long value(Village buyer, ResourceId good, long units) {
        var curve = market.prices().find(good).orElseThrow().curve(buyer.population());
        return market.saleValue(curve, buyer.stockpile().amount(good), units, 0);
    }
}
