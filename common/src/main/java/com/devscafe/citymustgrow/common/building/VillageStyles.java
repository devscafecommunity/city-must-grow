package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.content.ContentCodecs;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Style;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The building styles of the data packs ({@code data/<ns>/citymustgrow/style/*.json}, R2.13): read
 * once, then each village dresses its templates in the style of its landscape (the first by id if
 * several claim it) and in its own colour ({@link Look}).
 *
 * <pre>{@code
 * { "landscapes": ["jungle"],
 *   "replace": { "minecraft:oak_planks": "minecraft:jungle_planks" },
 *   "random": { "minecraft:cobblestone": { "minecraft:cobblestone": 3, "minecraft:mossy_cobblestone": 1 } },
 *   "weathering": true }
 * }</pre>
 */
public final class VillageStyles {

    public static final FileToIdConverter STYLES = FileToIdConverter.json("citymustgrow/style");

    private record StyleSpec(List<Landscape> landscapes, Map<ResourceId, ResourceId> replace,
                             Map<ResourceId, Map<ResourceId, Integer>> random, boolean weathering) {
    }

    private static final Codec<StyleSpec> STYLE = RecordCodecBuilder.create(instance -> instance.group(
            ContentCodecs.LANDSCAPE.listOf().optionalFieldOf("landscapes", List.of()).forGetter(StyleSpec::landscapes),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, VillageCodecs.RESOURCE_ID)
                    .optionalFieldOf("replace", Map.of()).forGetter(StyleSpec::replace),
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.unboundedMap(VillageCodecs.RESOURCE_ID, Codec.intRange(0, 1_000)))
                    .optionalFieldOf("random", Map.of()).forGetter(StyleSpec::random),
            Codec.BOOL.optionalFieldOf("weathering", false).forGetter(StyleSpec::weathering)
    ).apply(instance, StyleSpec::new));

    private final Map<ResourceId, Style> byId;

    public VillageStyles(Map<ResourceId, Style> byId) {
        this.byId = Map.copyOf(new TreeMap<>(byId));
    }

    /** The styles of the server's data packs; a file that does not read is logged and left out. */
    public static VillageStyles load(ResourceManager resources) {
        var styles = new TreeMap<ResourceId, Style>();
        ContentLoader.scan(resources, STYLES, STYLE, problem -> CityMustGrow.LOG.warn("{}", problem))
                .forEach((id, spec) -> {
                    var styleId = ResourceId.of(id.getNamespace(), id.getPath());
                    try {
                        styles.put(styleId, new Style(styleId, java.util.Set.copyOf(spec.landscapes()), spec.replace(),
                                spec.random(), spec.weathering()));
                    } catch (IllegalArgumentException bad) {
                        CityMustGrow.LOG.warn("style {}: {}", styleId, bad.getMessage());
                    }
                });
        return new VillageStyles(styles);
    }

    public Optional<Style> find(ResourceId id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** The style of a landscape: the first by id that claims it. */
    public Optional<Style> forLandscape(Landscape landscape) {
        return new TreeMap<>(byId).values().stream().filter(style -> style.landscapes().contains(landscape)).findFirst();
    }

    /** The style of the village's landscape, if any. */
    public Optional<Style> of(Village village) {
        return forLandscape(village.site().landscape());
    }

    /** {@code template} dressed in the village's look: its landscape's style, its colour. */
    public ResourceId dress(ResourceId template, Village village) {
        return Look.of(village, of(village)).on(template);
    }

    public int size() {
        return byId.size();
    }
}
