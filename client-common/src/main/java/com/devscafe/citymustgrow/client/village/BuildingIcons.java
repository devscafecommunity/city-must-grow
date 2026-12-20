package com.devscafe.citymustgrow.client.village;

import java.util.Map;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The icon a kind of building shows in the village's tree: an item of what it is for (wheat for a
 * farm, a bell for the town hall). A workshop's grades share their first's; a building a data pack
 * added, with none of its own, shows bricks.
 */
public final class BuildingIcons {

    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("town_hall", "bell"),
            Map.entry("manor", "white_banner"),
            Map.entry("castle", "shield"),
            Map.entry("house", "oak_door"),
            Map.entry("improved_house", "spruce_door"),
            Map.entry("two_storey_house", "dark_oak_door"),
            Map.entry("farm", "wheat"),
            Map.entry("well", "water_bucket"),
            Map.entry("market", "emerald"),
            Map.entry("storehouse", "chest"),
            Map.entry("watchtower", "spyglass"),
            Map.entry("archer_tower", "bow"),
            Map.entry("garrison", "iron_sword"),
            Map.entry("chapel", "candle"),
            Map.entry("church", "white_stained_glass"),
            Map.entry("cathedral", "yellow_stained_glass"),
            Map.entry("builders_workshop", "crafting_table"),
            Map.entry("farmstead", "loom"),
            Map.entry("fisher", "fishing_rod"),
            Map.entry("inn", "bread"),
            Map.entry("lodge", "rabbit_hide"),
            Map.entry("fletcher", "arrow"),
            Map.entry("forge", "anvil"),
            Map.entry("mason", "stonecutter"),
            Map.entry("tavern", "barrel"),
            Map.entry("stables", "saddle"));

    private BuildingIcons() {
    }

    /** The item id a building's icon is, by the building's id ({@code citymustgrow:forge_2} → {@code minecraft:anvil}). */
    static String iconOf(String building) {
        int colon = building.indexOf(':');
        var path = colon < 0 ? building : building.substring(colon + 1);
        var kind = path.replaceFirst("_\\d+$", "");
        return "minecraft:" + ICONS.getOrDefault(kind, "bricks");
    }

    public static ItemStack stack(String building) {
        var item = VillageNames.item(iconOf(building));
        return new ItemStack(item == Items.AIR ? Items.BRICKS : item);
    }
}
