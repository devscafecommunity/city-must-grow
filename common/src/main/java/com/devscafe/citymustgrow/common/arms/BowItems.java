package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.BowComponent;
import com.devscafe.citymustgrow.core.bow.BowArming;
import com.devscafe.citymustgrow.core.bow.BowWood;
import com.devscafe.citymustgrow.core.bow.Bowyer;
import com.devscafe.citymustgrow.core.bow.Fletchery;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The fletcher's bows as items (decision arco-e-flecheiro, phases 1 and 2): one per wood of {@link
 * Bowyer#DEFAULT}, each registered as {@code citymustgrow:bow_of_<wood>}, its own baseline the wood
 * alone. {@link #stack} dresses one with a string and a quality of its own (decision section 8), the
 * way {@link com.devscafe.citymustgrow.common.weapon.WeaponItem#stack} dresses a weapon's recipe.
 * Each loader registers {@link #all()} in its own window and {@link #bind binds} what it registered,
 * the same shape as {@link WeaponItems}.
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

    /**
     * A stack of what {@code arming} asks for, strung and worked its own way: empty where the wood,
     * string or quality is not one the fletcher (or the forge's qualities) knows.
     */
    public static Optional<ItemStack> stack(BowArming arming) {
        return stack(Bowyers.current(), Armouries.current(), arming);
    }

    public static Optional<ItemStack> stack(Bowyer bowyer, com.devscafe.citymustgrow.core.weapon.Armoury armoury,
                                            BowArming arming) {
        var wood = bowyer.wood(arming.wood());
        var string = bowyer.string(arming.string());
        var quality = armoury.quality(arming.quality());
        if (wood.isEmpty() || string.isEmpty() || quality.isEmpty()) {
            return Optional.empty();
        }
        var item = find(arming.wood());
        if (item.isEmpty()) {
            return Optional.empty();
        }
        var stats = Fletchery.combine(wood.get(), string.get(), quality.get());
        var stack = new ItemStack(item.get());
        stack.set(BowComponent.get(), arming);
        stack.set(DataComponents.MAX_DAMAGE, stats.durability());
        stack.set(DataComponents.DAMAGE, 0);
        stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(
                lore("citymustgrow.bow.tooltip.string", "citymustgrow.bow.string." + arming.string()),
                lore("citymustgrow.bow.tooltip.quality", "citymustgrow.weapon.quality." + arming.quality()))));
        return Optional.of(stack);
    }

    private static net.minecraft.network.chat.Component lore(String key, String valueKey) {
        return net.minecraft.network.chat.Component.translatable(key, net.minecraft.network.chat.Component.translatable(valueKey))
                .setStyle(net.minecraft.network.chat.Style.EMPTY.withItalic(false)
                        .withColor(net.minecraft.ChatFormatting.GRAY));
    }

    static Item create(BowWood wood, ResourceKey<Item> key) {
        var stats = Fletchery.combine(wood);
        return new OwnBowItem(new Item.Properties().setId(key).durability(stats.durability()).enchantable(1), stats);
    }
}
