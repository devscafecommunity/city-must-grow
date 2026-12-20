package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.arms.Grip;
import com.devscafe.citymustgrow.core.arms.Hold;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Which item is which kind of weapon (decision armas-e-maos §1): an item tag per proficiency,
 * {@code citymustgrow:weapons/<proficiency>}, and {@code citymustgrow:weapons/both_hands} for the
 * weapons that ask both hands. Data packs put other mods' weapons in them. An item in more than one
 * is the first proficiency's, in the proficiencies' order.
 */
public final class WeaponTags {

    public static final Map<Proficiency, TagKey<Item>> PROFICIENCIES = tags();
    public static final TagKey<Item> BOTH_HANDS = tag("weapons/both_hands");

    /** How a proficiency's weapons are held, when it is not one or both hands by the tag. */
    private static final Map<Proficiency, Grip> GRIPS = Map.of(
            Proficiency.SHIELD, Grip.SHIELD,
            Proficiency.BOW, Grip.RANGED,
            Proficiency.CROSSBOW, Grip.RANGED,
            Proficiency.THROWING, Grip.RANGED);

    private WeaponTags() {
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, path));
    }

    private static Map<Proficiency, TagKey<Item>> tags() {
        var map = new EnumMap<Proficiency, TagKey<Item>>(Proficiency.class);
        Arrays.stream(Proficiency.values()).forEach(proficiency -> map.put(proficiency, tag("weapons/" + proficiency.key())));
        return Collections.unmodifiableMap(map);
    }

    /** What a hand holding {@code stack} holds. */
    public static Hold hold(ItemStack stack) {
        if (stack.isEmpty()) {
            return Hold.EMPTY;
        }
        return Arrays.stream(Proficiency.values()).filter(proficiency -> stack.is(PROFICIENCIES.get(proficiency))).findFirst()
                .map(proficiency -> Hold.of(proficiency, GRIPS.getOrDefault(proficiency,
                        stack.is(BOTH_HANDS) ? Grip.TWO_HANDS : Grip.ONE_HAND)))
                .orElse(Hold.ITEM);
    }

    /** The proficiency a shot drills: a throw is throwing, an arrow or bolt its bow's or crossbow's. */
    public static Optional<Proficiency> shotFrom(AbstractArrow shot) {
        if (shot instanceof ThrownTrident || shot instanceof ThrownJavelin) {
            return Optional.of(Proficiency.THROWING);
        }
        var weapon = shot.getWeaponItem();
        return weapon == null ? Optional.empty() : hold(weapon).proficiency()
                .filter(proficiency -> proficiency == Proficiency.BOW || proficiency == Proficiency.CROSSBOW);
    }
}
