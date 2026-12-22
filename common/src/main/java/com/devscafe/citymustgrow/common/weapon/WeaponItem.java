package com.devscafe.citymustgrow.common.weapon;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.weapon.Armoury;
import com.devscafe.citymustgrow.core.weapon.DamageKind;
import com.devscafe.citymustgrow.core.weapon.HitRules;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import com.devscafe.citymustgrow.core.weapon.WeaponStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EitherHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.Weapon;

/**
 * The one item every melee weapon of the mod is (decision forja-e-armas, section 2): the weapon
 * itself is the {@link WeaponComponent recipe} on the stack. {@link #stack} makes a stack from a
 * recipe and writes on it everything the recipe comes to (attributes, uses, name, lore, the model's
 * layers and tint, the kind of damage), so the game needs nothing else to show and wield it.
 *
 * <p>The kinds of hit (section 3) are applied here, in {@link #getAttackDamageBonus}: the one place
 * vanilla asks an item what it adds to a hit, for players and mobs alike, on both loaders and with
 * no patch to the game. Armour ignored is paid as damage up front ({@link HitRules#bonus}).
 */
public final class WeaponItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "weapon");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);
    public static final Identifier REACH_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "weapon_reach");
    public static final Identifier KNOCKBACK_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "weapon_knockback");
    /** A bare hand's damage and attacks per second, which the item's modifiers add to. */
    private static final double HAND_DAMAGE = 1.0;
    private static final double HAND_SPEED = 4.0;
    /** What makes vanilla's spear one set in rest: the charge that strikes by speed, and the hold while it is used. */
    private static final List<DataComponentType<?>> IN_REST = List.of(DataComponents.KINETIC_WEAPON, DataComponents.USE_EFFECTS);
    private static final int SHORTEST_STAB_TICKS = 6;
    private static final double TICKS_PER_SECOND = 20.0;

    private static Item item;
    private static volatile HitRules rules = HitRules.DEFAULTS;

    private WeaponItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new WeaponItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the weapon item is not registered yet");
        }
        return item;
    }

    public static HitRules rules() {
        return rules;
    }

    /** The damage type of a kind of hit: {@code citymustgrow:cut}, {@code pierce}, {@code blunt}. */
    public static ResourceKey<DamageType> damageType(DamageKind kind) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, kind.key()));
    }

    /** The recipe a stack carries, if it is a weapon of ours. */
    public static Optional<WeaponRecipe> recipe(ItemStack stack) {
        return stack.isEmpty() ? Optional.empty() : Optional.ofNullable(stack.get(WeaponComponent.get()));
    }

    /** A stack of the weapon {@code recipe} describes, by what is loaded; empty if it is not a weapon. */
    public static Optional<ItemStack> stack(WeaponRecipe recipe) {
        return stack(Armouries.current(), recipe);
    }

    public static Optional<ItemStack> stack(Armoury armoury, WeaponRecipe recipe) {
        var computed = armoury.stats(recipe);
        if (computed.isEmpty()) {
            return Optional.empty();
        }
        var stats = computed.get();
        var family = armoury.family(recipe.family()).orElseThrow();
        var material = armoury.material(recipe.material()).orElseThrow();
        var tags = armoury.tags(recipe);
        var stack = new ItemStack(get());
        stack.set(WeaponComponent.get(), recipe);

        var modifiers = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
                        stats.attackDamage() - HAND_DAMAGE, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID,
                        stats.attackSpeed() - HAND_SPEED, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        if (stats.reach() != 0) {
            modifiers.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(REACH_ID, stats.reach(),
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
        if (stats.damage() == DamageKind.BLUNT) {
            modifiers.add(Attributes.ATTACK_KNOCKBACK, new AttributeModifier(KNOCKBACK_ID, rules.bluntKnockback(),
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers.build());
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        stack.set(DataComponents.MAX_DAMAGE, stats.durability());
        stack.set(DataComponents.DAMAGE, 0);
        stack.set(DataComponents.WEAPON, new Weapon(1, tags.contains(HitRules.AXE) ? (float) rules.axeDisableSeconds() : 0f));
        stack.set(DataComponents.DAMAGE_TYPE, new EitherHolder<>(damageType(stats.damage())));
        stack.set(DataComponents.ITEM_NAME, name(recipe));
        stack.set(DataComponents.LORE, new ItemLore(lore(recipe, stats)));

        var layers = new ArrayList<String>();
        for (var slot : Slot.values()) {
            layers.add(recipe.part(slot).map(part -> family.frame() + "/" + part).orElse(""));
        }
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.copyOf(layers),
                List.of(0xFF000000 | material.tint())));
        if (stats.levelled()) {
            level(stack, stats);
        }
        return Optional.of(stack);
    }

    /**
     * Sets a pole weapon that thrusts in rest as vanilla's spear is (the player's word: vanilla's
     * lances can be put forward): it carries the iron spear's own charge and its hold while used,
     * and stabs where it swung. It tells its reach itself, the arm's and its own: whoever charges
     * with it is asked for one, and only a player has an arm's reach to answer with (a monster that
     * picked one up and levelled it would stop the server).
     */
    private static void level(ItemStack stack, WeaponStats stats) {
        IN_REST.forEach(component -> stack.copyFrom(component, Items.IRON_SPEAR.components()));
        stack.set(DataComponents.SWING_ANIMATION, stab(stats.attackSpeed()));
        float reach = (float) (Player.DEFAULT_ENTITY_INTERACTION_RANGE + stats.reach());
        stack.set(DataComponents.ATTACK_RANGE, new AttackRange(0, reach, 0,
                reach + Player.CREATIVE_ENTITY_INTERACTION_RANGE_MODIFIER_VALUE, 0, 1));
    }

    /** A stab in place of the swing, as long as half the time between two blows (and no shorter than a pole's shortest). */
    public static SwingAnimation stab(double attacksPerSecond) {
        return new SwingAnimation(SwingAnimationType.STAB,
                Math.max(SHORTEST_STAB_TICKS, (int) Math.round(TICKS_PER_SECOND / attacksPerSecond / 2)));
    }

    /** "Balanced Steel Arming Sword" / "Espada de uma mão de aço, de bom equilíbrio": each language orders it. */
    public static Component name(WeaponRecipe recipe) {
        var family = Component.translatable("citymustgrow.weapon.family." + recipe.family());
        var material = Component.translatable("citymustgrow.weapon.material." + recipe.material());
        if (recipe.quality().equals("common")) {
            return Component.translatable("citymustgrow.weapon.name.plain", family, material);
        }
        return Component.translatable("citymustgrow.weapon.name", family, material,
                Component.translatable("citymustgrow.weapon.quality." + recipe.quality()));
    }

    /** The lines under the name: kind of hit, how it is held, mass, length, balance, the parts, the maker. */
    public static List<Component> lore(WeaponRecipe recipe, WeaponStats stats) {
        var lines = new ArrayList<Component>();
        lines.add(line("citymustgrow.weapon.tooltip.damage", Component.translatable("citymustgrow.weapon.damage." + stats.damage().key())));
        lines.add(line("citymustgrow.weapon.tooltip.hold", Component.translatable("citymustgrow.weapon.hold." + stats.hold().key())));
        lines.add(line("citymustgrow.weapon.tooltip.mass", String.format(Locale.ROOT, "%.2f", stats.massGrams() / 1000.0)));
        lines.add(line("citymustgrow.weapon.tooltip.length", Integer.toString(stats.lengthCm())));
        lines.add(line("citymustgrow.weapon.tooltip.balance", String.format(Locale.ROOT, "%.1f", stats.balanceCm())));
        MutableComponent parts = Component.empty();
        boolean first = true;
        for (var slot : Slot.values()) {
            var part = recipe.part(slot);
            if (part.isPresent()) {
                if (!first) {
                    parts.append(", ");
                }
                parts.append(Component.translatable("citymustgrow.weapon.part." + part.get()));
                first = false;
            }
        }
        lines.add(line("citymustgrow.weapon.tooltip.parts", parts));
        if (!recipe.maker().isEmpty()) {
            lines.add(line("citymustgrow.weapon.tooltip.maker", recipe.maker()));
        }
        return lines;
    }

    private static Component line(String key, Object argument) {
        return Component.translatable(key, argument).setStyle(Style.EMPTY.withItalic(false).withColor(ChatFormatting.GRAY));
    }

    /**
     * What the weapon's kind of hit adds against this target's armour; an axe also hews a raised
     * shield (vanilla takes it down through the stack's {@code weapon} component).
     */
    @Override
    public float getAttackDamageBonus(Entity target, float damage, DamageSource source) {
        if (!(target instanceof LivingEntity living)) {
            return 0;
        }
        var held = source.getWeaponItem();
        if (held == null && source.getEntity() instanceof LivingEntity attacker) {
            held = attacker.getMainHandItem();
        }
        if (held == null) {
            return 0;
        }
        return hit(held, living, damage);
    }

    /** The bonus of a hit of {@code damage} with {@code held} on {@code target}, wearing down a raised shield if an axe's. */
    public static float hit(ItemStack held, LivingEntity target, float damage) {
        var recipe = recipe(held);
        if (recipe.isEmpty()) {
            return 0;
        }
        var armoury = Armouries.current();
        if (!target.level().isClientSide() && target.isBlocking() && armoury.tags(recipe.get()).contains(HitRules.AXE)) {
            var shield = target.getItemBlockingWith();
            int more = (int) Math.round(damage * (rules.axeShieldDamage() - 1));
            if (shield != null && !shield.isEmpty() && more > 0) {
                shield.hurtAndBreak(more, target, target.getUsedItemHand());
            }
        }
        var kind = kind(held);
        if (kind.isEmpty()) {
            return 0;
        }
        return (float) rules.bonus(kind.get(), damage, target.getArmorValue(), target.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
    }

    /** The kind of hit a weapon stack gives, read from the damage type written on it. */
    public static Optional<DamageKind> kind(ItemStack stack) {
        var type = stack.get(DataComponents.DAMAGE_TYPE);
        if (type == null) {
            return Optional.empty();
        }
        var key = type.key();
        for (var kind : DamageKind.values()) {
            if (key.isPresent() && key.get().equals(damageType(kind))) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
