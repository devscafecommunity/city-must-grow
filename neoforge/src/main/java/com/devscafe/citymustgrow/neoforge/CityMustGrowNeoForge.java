package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import net.neoforged.fml.common.Mod;

@Mod(CityMustGrowApi.MOD_ID)
public final class CityMustGrowNeoForge {

    public CityMustGrowNeoForge() {
        CityMustGrow.bootstrap(new NeoForgePlatform());
    }
}
