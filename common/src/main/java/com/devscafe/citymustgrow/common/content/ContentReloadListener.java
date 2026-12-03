package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads City Must Grow content from data packs on server start and on {@code /reload}.
 * Parsing happens off-thread in {@link #prepare}; the swap happens on the server thread.
 */
public final class ContentReloadListener extends SimplePreparableReloadListener<WorldContent> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "content");

    private final ContentHolder holder;
    private final int nutritionPerVillager;

    public ContentReloadListener(ContentHolder holder, int nutritionPerVillager) {
        this.holder = holder;
        this.nutritionPerVillager = nutritionPerVillager;
    }

    @Override
    protected WorldContent prepare(ResourceManager resources, ProfilerFiller profiler) {
        return ContentLoader.load(resources, nutritionPerVillager, problem -> CityMustGrow.LOG.error("{}", problem));
    }

    @Override
    protected void apply(WorldContent content, ResourceManager resources, ProfilerFiller profiler) {
        holder.update(content);
        CityMustGrow.LOG.info("City Must Grow content loaded: {} jobs, {} foods, {} rules",
                content.economy().jobs().size(), content.economy().diet().nutrition().size(),
                content.rules().rules().size());
    }
}
