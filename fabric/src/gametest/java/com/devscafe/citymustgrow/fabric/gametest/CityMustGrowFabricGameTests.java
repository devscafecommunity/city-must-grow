package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.gametest.CityMustGrowGameTests;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Registers the shared GameTest functions in the vanilla registry (Fabric test-only mod). */
public final class CityMustGrowFabricGameTests implements ModInitializer {

    @Override
    public void onInitialize() {
        CityMustGrowGameTests.registerAll((key, test) -> Registry.register(BuiltInRegistries.TEST_FUNCTION, key, test));
    }
}
