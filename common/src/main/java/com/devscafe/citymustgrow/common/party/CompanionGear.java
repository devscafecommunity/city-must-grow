package com.devscafe.citymustgrow.common.party;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.core.party.Growth;
import com.devscafe.citymustgrow.protocol.CompanionGearMenu;
import com.devscafe.citymustgrow.protocol.Gear;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * A companion's gear and growth on their body (decision mestre-da-caravana §4): each slot wears
 * what the player gave them, or else their troop's own kit; their level is health and what they
 * learned of Combat is weight to each blow (transient modifiers, given again with every body). What
 * they were given goes back to the player when they leave the party.
 */
final class CompanionGear {

    static final Identifier LEVEL = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "companion_level");
    static final Identifier COMBAT = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "companion_combat");
    private static final double PERCENT = 100.0;

    private CompanionGear() {
    }

    /** What their troop's kit puts in {@code slot}: the persona's item, its helmet dyed with the insignia. */
    static ItemStack kit(Optional<Persona> persona, EquipmentSlot slot) {
        var item = persona.map(found -> found.equipment().get(slot)).orElse(null);
        if (item == null) {
            return ItemStack.EMPTY;
        }
        var stack = new ItemStack(item);
        var insignia = persona.flatMap(Persona::insignia);
        if (slot == EquipmentSlot.HEAD && insignia.isPresent() && stack.is(net.minecraft.tags.ItemTags.DYEABLE)) {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(insignia.get() & 0xFFFFFF));
        }
        return stack;
    }

    /** What they wear in each slot: what they were given, else the kit. */
    static List<ItemStack> worn(List<ItemStack> given, Optional<Persona> persona) {
        var worn = new ArrayList<ItemStack>();
        for (int i = 0; i < CompanionGearMenu.SIZE; i++) {
            var mine = i < given.size() ? given.get(i) : ItemStack.EMPTY;
            worn.add(mine.isEmpty() ? kit(persona, CompanionGearMenu.WORN.get(i)) : mine.copy());
        }
        return worn;
    }

    /** Dresses {@code body} in {@code given} over its troop's kit; nothing they wear is ever dropped. */
    static void dress(Actor body, List<ItemStack> given, Optional<Persona> persona) {
        var worn = worn(given, persona);
        for (int i = 0; i < CompanionGearMenu.SIZE; i++) {
            var slot = CompanionGearMenu.WORN.get(i);
            if (!ItemStack.matches(body.getItemBySlot(slot), worn.get(i))) {
                body.setItemSlot(slot, worn.get(i));
            }
            body.setDropChance(slot, 0);
        }
    }

    /** Their level as health over the troop's, what they learned of Combat as weight to each blow. */
    static void strengthen(Actor body, int level, int combatLearned) {
        var health = body.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.addOrUpdateTransientModifier(new AttributeModifier(LEVEL, Growth.healthBonus(level),
                    AttributeModifier.Operation.ADD_VALUE));
        }
        var attack = body.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) {
            attack.addOrUpdateTransientModifier(new AttributeModifier(COMBAT, Growth.attackPercent(combatLearned) / PERCENT,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    /** The gear as the screens draw it (a figure far away): ids of what is worn, the kit where nothing was given. */
    static Gear shown(List<ItemStack> given, Optional<Persona> persona, Gear kit) {
        var ids = new ArrayList<String>();
        for (var stack : worn(given, persona)) {
            ids.add(stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        return new Gear(ids, kit.dye(), kit.mount());
    }

    /** The store behind a companion's gear menu: what is put in or taken out is written back at once. */
    static SimpleContainer container(PartySavedData data, UUID player, String member) {
        var box = new SimpleContainer(CompanionGearMenu.SIZE);
        var given = data.gear(player, member);
        for (int i = 0; i < CompanionGearMenu.SIZE; i++) {
            box.setItem(i, given.get(i).copy());
        }
        box.addListener(changed -> {
            var stacks = new ArrayList<ItemStack>();
            for (int i = 0; i < CompanionGearMenu.SIZE; i++) {
                stacks.add(changed.getItem(i));
            }
            data.gear(player, member, stacks);
        });
        return box;
    }

    /** {@code given} back into {@code player}'s inventory; what does not fit falls at their feet. */
    static void giveBack(ServerPlayer player, List<ItemStack> given) {
        for (var stack : given) {
            if (stack.isEmpty()) {
                continue;
            }
            var copy = stack.copy();
            if (!player.getInventory().add(copy)) {
                player.drop(copy, false);
            }
        }
    }
}
