package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.core.arms.Crest;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

/**
 * Paints a {@link Crest} (armas-e-maos: "suporte a brasões no escudo", one per village or family)
 * onto a shield item stack, as the {@code minecraft:banner_patterns} component a loom paints on a
 * vanilla shield. The component is the record of whose shield it is. Vanilla's own shield draws
 * it; the mod's shields, a plate of boxes cut to their outline (armas-e-maos §10), do not draw it
 * yet: that needs the crest as a layer of their own model.
 */
public final class ShieldCrests {

    private ShieldCrests() {
    }

    /** The shield's crest after painting {@code crest} on it with the registry's own patterns. */
    public static ItemStack apply(ItemStack shield, Crest crest, HolderGetter<BannerPattern> patterns) {
        var builder = new BannerPatternLayers.Builder();
        patterns.get(patternKey(crest)).ifPresent(pattern -> builder.add(pattern, DyeColor.byName(crest.dyeColor(), DyeColor.WHITE)));
        shield.set(DataComponents.BANNER_PATTERNS, builder.build());
        return shield;
    }

    private static ResourceKey<BannerPattern> patternKey(Crest crest) {
        return ResourceKey.create(net.minecraft.core.registries.Registries.BANNER_PATTERN,
                net.minecraft.resources.Identifier.withDefaultNamespace(crest.pattern()));
    }
}
