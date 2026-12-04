package com.devscafe.citymustgrow.core.port;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Port: goods left the village's warehouse chest while these players had it open, without being
 * paid for (the market is the way to buy). The stock already reflects it; the adapter decides what
 * it means for them (reputation).
 */
@FunctionalInterface
public interface StorehouseTakes {

    StorehouseTakes NONE = (village, takers, goods) -> {
    };

    void taken(Village village, Set<UUID> takers, Map<ResourceId, Long> goods);
}
