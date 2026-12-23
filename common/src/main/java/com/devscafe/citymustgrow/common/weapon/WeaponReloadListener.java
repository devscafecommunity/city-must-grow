package com.devscafe.citymustgrow.common.weapon;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.weapon.Armoury;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Loads what weapons are made of ({@link Armouries}) on server start and on {@code /reload}. */
public final class WeaponReloadListener extends SimplePreparableReloadListener<Armoury> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "weapons");

    @Override
    protected Armoury prepare(ResourceManager resources, ProfilerFiller profiler) {
        return Armouries.load(resources, problem -> CityMustGrow.LOG.warn("City Must Grow weapons: {}", problem));
    }

    @Override
    protected void apply(Armoury loaded, ResourceManager resources, ProfilerFiller profiler) {
        Armouries.use(loaded);
        com.devscafe.citymustgrow.common.forge.ForgeRules.load(resources);
        com.devscafe.citymustgrow.common.apprentice.Crafts.load(resources);
        CityMustGrow.LOG.info("City Must Grow weapons loaded: {} families, {} parts, {} materials, {} qualities",
                loaded.families().size(), loaded.parts().size(), loaded.materials().size(), loaded.qualities().size());
    }
}
