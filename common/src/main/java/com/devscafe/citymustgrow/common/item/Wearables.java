package com.devscafe.citymustgrow.common.item;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import java.util.Map;

/**
 * Veste de Peregrino (decision itens-do-mod): a light, cosmetic 4-piece set tying travel to the
 * kingdom's map, built to exercise the whole item-asset pipeline (inventory icon, equipped-on-model
 * texture, 3D preview via {@code tools/itemsmith}) end to end. Stats roughly at leather tier; this
 * is a pipeline demo, not new combat design.
 *
 * <p>One shared {@link ArmorMaterial} with its own {@link net.minecraft.world.item.equipment.EquipmentAsset}
 * id (never a vanilla one: a set that reused e.g. {@code EquipmentAssets.LEATHER} would show
 * vanilla's own leather texture on the model, not ours) and four items, registered identically on
 * both loaders exactly like {@link com.devscafe.citymustgrow.common.map.KingdomMapItem}.
 */
public final class Wearables {

    /**
     * The equipment asset {@code assets/citymustgrow/equipment/pilgrim.json} + its two textures.
     *
     * <p>Not {@code EquipmentAssets.createId}: that helper always prepends the {@code minecraft}
     * namespace (confirmed against the 1.21.11 jar, it calls {@code Identifier.withDefaultNamespace}
     * unconditionally), so a mod's own id must be built directly against its {@code ROOT_ID}.
     */
    public static final ResourceKey<net.minecraft.world.item.equipment.EquipmentAsset> PILGRIM_ASSET =
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "pilgrim"));

    public static final ArmorMaterial PILGRIM_MATERIAL = new ArmorMaterial(
            9, // durability unit, as leather's
            Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 3, ArmorType.LEGGINGS, 2, ArmorType.BOOTS, 1),
            15, // enchantment value, as leather's
            SoundEvents.ARMOR_EQUIP_LEATHER,
            0.0f,
            0.0f,
            ItemTags.WOOL,
            PILGRIM_ASSET);

    public static final Identifier HOOD_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "pilgrim_hood");
    public static final Identifier CLOAK_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "pilgrim_cloak");
    public static final Identifier LEGGINGS_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "pilgrim_leggings");
    public static final Identifier BOOTS_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "pilgrim_boots");

    public static final ResourceKey<Item> HOOD_KEY = ResourceKey.create(Registries.ITEM, HOOD_ID);
    public static final ResourceKey<Item> CLOAK_KEY = ResourceKey.create(Registries.ITEM, CLOAK_ID);
    public static final ResourceKey<Item> LEGGINGS_KEY = ResourceKey.create(Registries.ITEM, LEGGINGS_ID);
    public static final ResourceKey<Item> BOOTS_KEY = ResourceKey.create(Registries.ITEM, BOOTS_ID);

    private static Item hood;
    private static Item cloak;
    private static Item leggings;
    private static Item boots;

    private Wearables() {
    }

    public static Item createHood() {
        return new Item(new Item.Properties().humanoidArmor(PILGRIM_MATERIAL, ArmorType.HELMET).setId(HOOD_KEY).stacksTo(1));
    }

    public static Item createCloak() {
        return new Item(new Item.Properties().humanoidArmor(PILGRIM_MATERIAL, ArmorType.CHESTPLATE).setId(CLOAK_KEY).stacksTo(1));
    }

    public static Item createLeggings() {
        return new Item(new Item.Properties().humanoidArmor(PILGRIM_MATERIAL, ArmorType.LEGGINGS).setId(LEGGINGS_KEY).stacksTo(1));
    }

    public static Item createBoots() {
        return new Item(new Item.Properties().humanoidArmor(PILGRIM_MATERIAL, ArmorType.BOOTS).setId(BOOTS_KEY).stacksTo(1));
    }

    public static void bind(Item hood, Item cloak, Item leggings, Item boots) {
        Wearables.hood = hood;
        Wearables.cloak = cloak;
        Wearables.leggings = leggings;
        Wearables.boots = boots;
    }

    public static Item hood() {
        return require(hood);
    }

    public static Item cloak() {
        return require(cloak);
    }

    public static Item leggings() {
        return require(leggings);
    }

    public static Item boots() {
        return require(boots);
    }

    /** Every piece, in the order the creative tab should show them. */
    public static Item[] all() {
        return new Item[]{require(hood), require(cloak), require(leggings), require(boots)};
    }

    private static Item require(Item item) {
        if (item == null) {
            throw new IllegalStateException("the pilgrim's garb is not registered yet");
        }
        return item;
    }
}
