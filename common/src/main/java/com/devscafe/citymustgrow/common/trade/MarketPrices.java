package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.MarketTerms;
import com.devscafe.citymustgrow.core.trade.PriceList;
import java.util.Map;
import java.util.Set;

/** The market built from the loaded price files; replaced as a whole on every (re)load. */
public final class MarketPrices {

    private volatile Market market = new Market(PriceList.NONE, MarketTerms.DEFAULT);
    private volatile PriceFiles.Catalogue catalogue = PriceFiles.Catalogue.NONE;

    public Market market() {
        return market;
    }

    /** The goods a profession's stall shows first. */
    public Set<ResourceId> stall(ResourceId profession) {
        return catalogue.stall(profession);
    }

    /** How rare a good is, from the price files (0: not at all). */
    public double rarity(ResourceId item) {
        return catalogue.rarity(item);
    }

    public void update(PriceList prices) {
        update(new PriceFiles.Catalogue(prices, Map.of()));
    }

    public void update(PriceFiles.Catalogue loaded) {
        catalogue = loaded;
        market = new Market(loaded.prices(), MarketTerms.DEFAULT);
    }
}
