package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.arms.Armoury;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.devscafe.citymustgrow.core.arms.Weapon;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * The mod's weapons as items (decision armas-e-maos §2), made from the core's {@link Armoury} with
 * the 1.21.11 item components: damage and speed as attribute modifiers, reach as
 * {@code minecraft:attack_range}, a stab as {@code minecraft:swing_animation}, knocking a shield
 * down as {@code minecraft:weapon}, a shield as {@code minecraft:blocks_attacks} on vanilla's
 * {@link ShieldItem} (the first person raises only that class as a shield; any other blocking item
 * gets the old sword-block turn of the hand, which takes a shield's model out of the view). Iron
 * all. Each loader registers {@link #all()} in its own window and {@link #bind binds} what it registered.
 */
public final class WeaponItems {

    /** A weapon's registry key and how to make its item. */
    public record Entry(Weapon weapon, ResourceKey<Item> key) {

        public Item create() {
            return WeaponItems.create(weapon, key);
        }
    }

    private static final ToolMaterial IRON = ToolMaterial.IRON;
    private static final double PERCENT = 100.0;
    /** Shields below this much damage are not worn (the vanilla shield's). */
    private static final float SHIELD_WEAR_THRESHOLD = 3f;
    /** Mobs (soldiers) wield a reach weapon at three quarters of its reach. */
    private static final float MOB_REACH = 0.75f;
    private static final float CREATIVE_REACH = 2f;
    private static final float HITBOX_MARGIN = 0.3f;
    private static final int JAVELIN_STACK = 4;

    private static final Map<String, Item> BOUND = new LinkedHashMap<>();

    private WeaponItems() {
    }

    public static Identifier id(String weapon) {
        return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, weapon);
    }

    /** Every weapon of the table, in its order. */
    public static List<Entry> all() {
        return Armoury.DEFAULT.weapons().stream().map(weapon -> new Entry(weapon, ResourceKey.create(Registries.ITEM, id(weapon.id()))))
                .toList();
    }

    public static void bind(Entry entry, Item registered) {
        BOUND.put(entry.weapon().id(), registered);
    }

    /** The registered item of weapon {@code id}. */
    public static Item get(String id) {
        return Optional.ofNullable(BOUND.get(id)).orElseThrow(() -> new IllegalStateException("weapon " + id + " is not registered yet"));
    }

    /** Every registered weapon item, in the table's order (the creative tab). */
    public static List<Item> items() {
        return List.copyOf(BOUND.values());
    }

    /**
     * The table's shields alone, the only ones of the plain iron set still worth their own row in
     * the creative tab (decision armas-e-maos, playtest 2026-12-26): the melee weapons and the bow
     * and javelin of this set are superseded by the forge's crafted ones ({@link
     * com.devscafe.citymustgrow.common.item.CreativeTabs#sampleWeapons}), and a javelin of its own
     * design is still to come.
     */
    public static List<Item> shields() {
        return all().stream().filter(entry -> entry.weapon().grip() == com.devscafe.citymustgrow.core.arms.Grip.SHIELD)
                .map(entry -> get(entry.weapon().id())).toList();
    }

    /**
     * The plain iron set's melee weapons, bow and javelin: still registered (mobs, tests and {@link
     * com.devscafe.citymustgrow.common.arms.ThrownJavelin}'s fallback stack use them) but, since the
     * playtest of 2026-12-26, deliberately shown on none of the tabs ({@link #shields} took their
     * place): they are not {@link #items}' every weapon any more, only this complement of it.
     */
    public static java.util.Set<String> hidden() {
        return all().stream().filter(entry -> entry.weapon().grip() != com.devscafe.citymustgrow.core.arms.Grip.SHIELD)
                .map(entry -> entry.weapon().id()).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    static Item create(Weapon weapon, ResourceKey<Item> key) {
        var properties = new Item.Properties().setId(key);
        return switch (weapon.grip()) {
            case ONE_HAND, TWO_HANDS -> new Item(melee(weapon, properties));
            case SHIELD -> new ShieldItem(shield(weapon, weapon.shield().orElseThrow(), properties));
            default -> weapon.proficiency() == Proficiency.BOW
                    ? new LongbowItem(properties.durability(weapon.durability()).enchantable(1))
                    : new JavelinItem(properties.stacksTo(JAVELIN_STACK), weapon.damage());
        };
    }

    private static Item.Properties melee(Weapon weapon, Item.Properties properties) {
        properties.durability(weapon.durability()).repairable(IRON.repairItems()).enchantable(IRON.enchantmentValue())
                .attributes(ItemAttributeModifiers.builder()
                        .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, weapon.damageModifier(),
                                AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                        .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, weapon.speedModifier(),
                                AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                        .build())
                .component(DataComponents.WEAPON, new net.minecraft.world.item.component.Weapon(1, weapon.disablesShield()));
        if (!weapon.reachesLikeAHand()) {
            properties.component(DataComponents.ATTACK_RANGE, new AttackRange(weapon.minReach(), weapon.reach(), weapon.minReach(),
                    weapon.reach() + CREATIVE_REACH, HITBOX_MARGIN, MOB_REACH));
        }
        if (weapon.stab()) {
            properties.component(DataComponents.SWING_ANIMATION, WeaponItem.stab(weapon.speed()));
        }
        return properties;
    }

    private static Item.Properties shield(Weapon weapon, Weapon.Shield shield, Item.Properties properties) {
        var modifiers = ItemAttributeModifiers.builder();
        if (shield.armor() != 0) {
            modifiers.add(Attributes.ARMOR, new AttributeModifier(id("shield/" + weapon.id() + "/armor"), shield.armor(),
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.OFFHAND);
        }
        if (shield.speedPercent() != 0) {
            modifiers.add(Attributes.MOVEMENT_SPEED, new AttributeModifier(id("shield/" + weapon.id() + "/speed"),
                    shield.speedPercent() / PERCENT, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), EquipmentSlotGroup.OFFHAND);
        }
        return properties.durability(weapon.durability()).repairable(ItemTags.PLANKS).equippableUnswappable(EquipmentSlot.OFFHAND)
                .attributes(modifiers.build())
                .component(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(shield.delay(), 1f,
                        List.of(new BlocksAttacks.DamageReduction(shield.angle(), Optional.empty(), 0f, shield.blocked())),
                        new BlocksAttacks.ItemDamageFunction(SHIELD_WEAR_THRESHOLD, 1f, 1f), Optional.of(DamageTypeTags.BYPASSES_SHIELD),
                        Optional.of(SoundEvents.SHIELD_BLOCK), Optional.of(SoundEvents.SHIELD_BREAK)))
                .component(DataComponents.BREAK_SOUND, SoundEvents.SHIELD_BREAK);
    }
}
