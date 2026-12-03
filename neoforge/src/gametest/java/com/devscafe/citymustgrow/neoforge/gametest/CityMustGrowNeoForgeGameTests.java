package com.devscafe.citymustgrow.neoforge.gametest;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.gametest.CityMustGrowGameTests;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the shared GameTest functions in the vanilla registry (NeoForge test-only mod). */
@Mod("citymustgrow_gametest")
public final class CityMustGrowNeoForgeGameTests {

    public CityMustGrowNeoForgeGameTests(IEventBus modBus) {
        DeferredRegister<Consumer<GameTestHelper>> functions =
                DeferredRegister.create(Registries.TEST_FUNCTION, CityMustGrowApi.MOD_ID);
        CityMustGrowGameTests.registerAll((key, test) -> functions.register(key.identifier().getPath(), () -> test));
        functions.register(modBus);
    }
}
