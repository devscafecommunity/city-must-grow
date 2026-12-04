package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Optional;

/** One player trading with one village: looked up again on every click, so a removed village closes the market. */
record MarketSession(VillageRepository villages, VillageId villageId, MarketService service, TraderId trader) {

    Optional<Village> village() {
        return villages.find(villageId);
    }
}
