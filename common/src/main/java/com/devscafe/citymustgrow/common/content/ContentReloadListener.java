package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads City Must Grow content from data packs on server start and on {@code /reload}.
 * Parsing happens off-thread in {@link #prepare}; the swap happens on the server thread. A reload
 * is atomic: if loading fails outright the previous configuration stays, and files with problems
 * are reported (file, field, reason) and left out while the others load.
 */
public final class ContentReloadListener extends SimplePreparableReloadListener<Optional<WorldContent>> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "content");

    private final ContentHolder holder;
    private final int nutritionPerVillager;

    public ContentReloadListener(ContentHolder holder, int nutritionPerVillager) {
        this.holder = holder;
        this.nutritionPerVillager = nutritionPerVillager;
    }

    @Override
    protected Optional<WorldContent> prepare(ResourceManager resources, ProfilerFiller profiler) {
        try {
            return Optional.of(ContentLoader.load(resources, nutritionPerVillager,
                    problem -> CityMustGrow.LOG.error("{}", problem)));
        } catch (RuntimeException failure) {
            CityMustGrow.LOG.error("City Must Grow content could not be loaded; keeping the previous configuration", failure);
            return Optional.empty();
        }
    }

    @Override
    protected void apply(Optional<WorldContent> loaded, ResourceManager resources, ProfilerFiller profiler) {
        if (loaded.isEmpty()) {
            return;
        }
        var content = loaded.get();
        holder.update(content);
        CityMustGrow.LOG.info("City Must Grow content loaded: {} jobs, {} foods, {} rules",
                content.economy().jobs().size(), content.economy().diet().nutrition().size(),
                content.rules().rules().size());
    }
}
