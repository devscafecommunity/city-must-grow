package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Map;

/**
 * Built-in economy until data packs can define it: vanilla villager food values and three
 * jobs. Tuned so one farmer feeds about four villagers.
 */
public final class DefaultEconomy {

    public static final ResourceId FARMER = ResourceId.parse("minecraft:farmer");
    public static final ResourceId WOODCUTTER = ResourceId.parse("citymustgrow:woodcutter");
    public static final ResourceId MINER = ResourceId.parse("citymustgrow:miner");

    private DefaultEconomy() {
    }

    public static Economy create() {
        var diet = new Diet(Map.of(
                id("bread"), 4,
                id("carrot"), 1,
                id("potato"), 1,
                id("beetroot"), 1), 2);
        return new Economy(List.of(
                new JobDefinition(FARMER, 0.5, List.of(
                        new Yield(id("bread"), 1.0),
                        new Yield(id("carrot"), 2.0),
                        new Yield(id("potato"), 2.0))),
                new JobDefinition(WOODCUTTER, 0.3, List.of(
                        new Yield(id("oak_log"), 6.0))),
                new JobDefinition(MINER, 0.2, List.of(
                        new Yield(id("cobblestone"), 12.0),
                        new Yield(id("coal"), 1.0)),
                        List.of(new Yield(id("emerald"), 0.15), new Yield(id("iron_ingot"), 0.25)))), diet);
    }

    private static ResourceId id(String path) {
        return ResourceId.of(ResourceId.DEFAULT_NAMESPACE, path);
    }
}
