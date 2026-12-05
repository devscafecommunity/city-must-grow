package com.devscafe.citymustgrow.core.village;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The generated houses, per biome, that may become a village's town hall: its big, plain family
 * houses (the two-story ones first), never a workshop (playtest: the bell went into the
 * blacksmith's), a temple or a hut. A village with none of them builds its own hall. Matched on the
 * structure template's path, so the zombie villages' copies count too.
 */
public final class HallCandidates {

    /** Per biome, best first. */
    public static final Map<String, List<String>> HOUSES = Map.of(
            "plains", List.of("plains_big_house_1", "plains_medium_house_1", "plains_medium_house_2"),
            "desert", List.of("desert_medium_house_1", "desert_medium_house_2"),
            "savanna", List.of("savanna_medium_house_1", "savanna_medium_house_2"),
            "taiga", List.of("taiga_medium_house_1", "taiga_medium_house_2", "taiga_medium_house_3",
                    "taiga_medium_house_4"),
            "snowy", List.of("snowy_medium_house_1", "snowy_medium_house_2", "snowy_medium_house_3"));

    private HallCandidates() {
    }

    /**
     * How good a town hall the house built from {@code templatePath} would be (0 is best), empty if
     * it may not be one. The path is like {@code village/plains/houses/plains_big_house_1}.
     */
    public static OptionalInt rank(String templatePath) {
        String name = templatePath.substring(templatePath.lastIndexOf('/') + 1);
        String biome = name.contains("_") ? name.substring(0, name.indexOf('_')) : name;
        var houses = HOUSES.getOrDefault(biome, List.of());
        int rank = houses.indexOf(name);
        return templatePath.contains("village/") && rank >= 0 ? OptionalInt.of(rank) : OptionalInt.empty();
    }
}
