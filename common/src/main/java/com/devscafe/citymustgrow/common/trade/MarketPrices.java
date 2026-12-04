package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceList;

/** The market built from the loaded price files; replaced as a whole on every (re)load. */
public final class MarketPrices {

    private volatile Market market = new Market(PriceList.NONE, MarketTerms.DEFAULT);

    public Market market() {
        return market;
    }

    public void update(PriceList prices) {
        market = new Market(prices, MarketTerms.DEFAULT);
    }
}
