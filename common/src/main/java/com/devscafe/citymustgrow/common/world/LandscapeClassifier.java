package com.devscafe.citymustgrow.common.world;

import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

/**
 * Maps a biome to a {@link Landscape} using vanilla biome tags, so modded biomes that use the
 * standard tags are classified too. Cherry groves are told by their key; otherwise the first
 * matching rule wins; anything else is plains.
 */
public final class LandscapeClassifier {

    private static final List<Map.Entry<TagKey<Biome>, Landscape>> RULES = List.of(
            Map.entry(BiomeTags.IS_OCEAN, Landscape.COAST),
            Map.entry(BiomeTags.IS_DEEP_OCEAN, Landscape.COAST),
            Map.entry(BiomeTags.IS_BEACH, Landscape.COAST),
            Map.entry(BiomeTags.IS_BADLANDS, Landscape.BADLANDS),
            Map.entry(BiomeTags.HAS_VILLAGE_DESERT, Landscape.DESERT),
            Map.entry(BiomeTags.HAS_VILLAGE_SNOWY, Landscape.SNOWY),
            Map.entry(BiomeTags.SPAWNS_SNOW_FOXES, Landscape.SNOWY),
            Map.entry(BiomeTags.IS_JUNGLE, Landscape.JUNGLE),
            Map.entry(BiomeTags.HAS_SWAMP_HUT, Landscape.SWAMP),
            Map.entry(BiomeTags.ALLOWS_SURFACE_SLIME_SPAWNS, Landscape.SWAMP),
            Map.entry(BiomeTags.IS_SAVANNA, Landscape.SAVANNA),
            Map.entry(BiomeTags.HAS_VILLAGE_SAVANNA, Landscape.SAVANNA),
            Map.entry(BiomeTags.IS_MOUNTAIN, Landscape.MOUNTAIN),
            Map.entry(BiomeTags.IS_HILL, Landscape.MOUNTAIN),
            Map.entry(BiomeTags.IS_TAIGA, Landscape.TAIGA),
            Map.entry(BiomeTags.HAS_VILLAGE_TAIGA, Landscape.TAIGA),
            Map.entry(BiomeTags.IS_FOREST, Landscape.FOREST));

    private LandscapeClassifier() {
    }

    public static Landscape classify(Holder<Biome> biome) {
        if (biome.is(Biomes.CHERRY_GROVE)) {
            return Landscape.CHERRY; // no vanilla tag of its own, and it is a mountain biome too
        }
        return RULES.stream()
                .filter(rule -> biome.is(rule.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(Landscape.PLAINS);
    }
}
