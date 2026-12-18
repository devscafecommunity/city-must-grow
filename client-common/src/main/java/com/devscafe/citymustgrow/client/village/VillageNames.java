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

    /** A village level by its name ({@code citymustgrow.level.3}), "level 7" for one a data pack added. */
    public static Component level(int level) {
        return Component.translatableWithFallback("citymustgrow.level." + level, "level " + level);
    }

    /** {@code citymustgrow:shelter} → "Shelter" ({@code citymustgrow.need.shelter}). */
    public static Component need(String id) {
        var path = path(id);
        return Component.translatableWithFallback("citymustgrow.need." + path, pretty(path));
    }

    /** {@code citymustgrow:lamps} → "Lamps" ({@code citymustgrow.work.lamps}): a work that is no building. */
    public static Component work(String id) {
        var path = path(id);
        return Component.translatableWithFallback("citymustgrow.work." + path, pretty(path));
    }

    /**
     * What a level counts: a building for {@code built.<id>} and {@code buildings.<id>}, else the
     * metric by its own name ({@code citymustgrow.metric.population}).
     */
    public static Component metric(String metric) {
        for (var family : java.util.List.of("built.", "buildings.")) {
            if (metric.startsWith(family)) {
                return building(metric.substring(family.length()));
            }
        }
        return Component.translatableWithFallback("citymustgrow.metric." + metric, pretty(metric));
    }

    /** A line of the chronicle ({@code citymustgrow.chronicle.level_up}), with its number. */
    public static Component event(String key, long amount) {
        return Component.translatableWithFallback("citymustgrow.chronicle." + key, pretty(key) + " (%s)", amount);
    }

    /**
     * Vanilla professions by their own name; the mod's jobs by {@code citymustgrow.job.<name>}; troops by
     * {@code citymustgrow.troop.<culture>.<name>}.
     */
    public static Component job(String id) {
        var parsed = Identifier.tryParse(id);
        if (parsed != null && parsed.getNamespace().equals("minecraft")) {
            return Component.translatableWithFallback("entity.minecraft.villager." + parsed.getPath(), pretty(parsed.getPath()));
        }
        var path = path(id);
        if (path.startsWith("troop/")) {
            // A troop (decision arvores-de-tropas): citymustgrow:troop/desert/spearman → citymustgrow.troop.desert.spearman.
            return Component.translatableWithFallback("citymustgrow." + path.replace('/', '.'),
                    pretty(path.substring(path.lastIndexOf('/') + 1)));
        }
        var language = net.minecraft.locale.Language.getInstance();
        if (!language.has("citymustgrow.job." + path) && language.has("citymustgrow.persona." + path)) {
            return Component.translatable("citymustgrow.persona." + path);
        }
        return Component.translatableWithFallback("citymustgrow.job." + path, pretty(path));
    }

    /** An entity type by its own name ({@code minecraft:zombie} → "Zombie"). */
    public static Component entity(String id) {
        var parsed = Identifier.tryParse(id);
        return parsed == null ? Component.literal(id)
                : BuiltInRegistries.ENTITY_TYPE.getOptional(parsed).map(net.minecraft.world.entity.EntityType::getDescription)
                        .orElseGet(() -> Component.literal(pretty(path(id))));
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
