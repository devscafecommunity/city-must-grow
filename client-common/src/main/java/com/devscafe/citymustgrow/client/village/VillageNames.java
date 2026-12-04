package com.devscafe.citymustgrow.client.village;

import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Turns the ids the server sends into names in the player's language. */
public final class VillageNames {

    private VillageNames() {
    }

    /** {@code citymustgrow:house} → "House" ({@code citymustgrow.building.house}). */
    public static Component building(String id) {
        var path = path(id);
        return Component.translatableWithFallback("citymustgrow.building." + path, pretty(path));
    }

    /** Vanilla professions by their own name; the mod's jobs by {@code citymustgrow.job.<name>}. */
    public static Component job(String id) {
        var parsed = Identifier.tryParse(id);
        if (parsed != null && parsed.getNamespace().equals("minecraft")) {
            return Component.translatableWithFallback("entity.minecraft.villager." + parsed.getPath(), pretty(parsed.getPath()));
        }
        var path = path(id);
        return Component.translatableWithFallback("citymustgrow.job." + path, pretty(path));
    }

    /** An item's own name, or a tag ({@code #minecraft:logs}) as {@code citymustgrow.tag.logs}. */
    public static Component material(String id) {
        if (id.startsWith("#")) {
            var path = path(id.substring(1));
            return Component.translatableWithFallback("citymustgrow.tag." + path, pretty(path));
        }
        var item = item(id);
        return item == Items.AIR ? Component.literal(pretty(path(id))) : item.getName(new ItemStack(item));
    }

    /** The item for an id, or air if the client does not know it (a tag, another mod's item). */
    public static Item item(String id) {
        var parsed = id.startsWith("#") ? null : Identifier.tryParse(id);
        return parsed == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(parsed).orElse(Items.AIR);
    }

    private static String path(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    /** {@code town_hall} → "Town hall": a readable fallback when a translation is missing. */
    static String pretty(String path) {
        var words = path.replace('_', ' ').trim();
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
