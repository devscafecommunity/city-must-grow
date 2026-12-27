package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.bow.BowWood;
import com.devscafe.citymustgrow.core.bow.Bowyer;
import com.devscafe.citymustgrow.core.bow.Fletchery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

/**
 * The fletcher's bows as items (decision arco-e-flecheiro, phase 1): one per wood of {@link
 * Bowyer#DEFAULT}, each registered as {@code citymustgrow:bow_of_<wood>}. Each loader registers
 * {@link #all()} in its own window and {@link #bind binds} what it registered, the same shape as
 * {@link WeaponItems}.
 */
public final class BowItems {

    /** A wood's registry key and how to make its item. */
    public record Entry(BowWood wood, ResourceKey<Item> key) {

        public Item create() {
            return BowItems.create(wood, key);
        }
    }

    private static final Map<String, Item> BOUND = new LinkedHashMap<>();

    private BowItems() {
    }

    public static Identifier id(String wood) {
        return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "bow_of_" + wood);
    }

    /** Every bow of the table, in its order. */
    public static List<Entry> all() {
        return Bowyer.DEFAULT.woods().stream().map(wood -> new Entry(wood, ResourceKey.create(Registries.ITEM, id(wood.id())))).toList();
    }

    public static void bind(Entry entry, Item registered) {
        BOUND.put(entry.wood().id(), registered);
    }

    /** The registered bow of wood {@code id}. */
    public static Item get(String id) {
        return Optional.ofNullable(BOUND.get(id)).orElseThrow(() -> new IllegalStateException("bow wood " + id + " is not registered yet"));
    }

    /** The registered bow of wood {@code id}, if that wood is bound. */
    public static Optional<Item> find(String id) {
        return Optional.ofNullable(BOUND.get(id));
    }

    /** Every registered bow, in the table's order (the creative tab's sample). */
    public static List<Item> items() {
        return List.copyOf(BOUND.values());
    }

    static Item create(BowWood wood, ResourceKey<Item> key) {
        var stats = Fletchery.combine(wood);
        return new OwnBowItem(new Item.Properties().setId(key).durability(stats.durability()).enchantable(1), stats.power(),
                stats.drawTicks());
    }
}
