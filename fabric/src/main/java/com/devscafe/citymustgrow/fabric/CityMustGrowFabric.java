package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.common.CityMustGrow;
import net.fabricmc.api.ModInitializer;

public final class CityMustGrowFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        CityMustGrow.bootstrap(new FabricPlatform());
    }
}
