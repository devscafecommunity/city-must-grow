package com.devscafe.citymustgrow.common.actor;

import com.devscafe.citymustgrow.protocol.Gear;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What the screens are told someone wears and rides, to show them whole in 3D (decision ui-kit
 * §figuras): a body in the world as it is now, its vehicle or else its persona's steed; one far away,
 * as their persona dresses them.
 */
public final class Gears {

    /** The body's slot for each of the gear's. */
    static final Map<Gear.Slot, EquipmentSlot> SLOTS = Map.of(Gear.Slot.MAINHAND, EquipmentSlot.MAINHAND,
            Gear.Slot.OFFHAND, EquipmentSlot.OFFHAND, Gear.Slot.HEAD, EquipmentSlot.HEAD, Gear.Slot.CHEST, EquipmentSlot.CHEST,
            Gear.Slot.LEGS, EquipmentSlot.LEGS, Gear.Slot.FEET, EquipmentSlot.FEET);

    private static final String WEAPON = com.devscafe.citymustgrow.common.weapon.WeaponItem.KEY.identifier().toString();

    private Gears() {
    }

    /** What {@code body} wears now, and rides: the beast under it, else its persona's steed. */
    public static Gear of(LivingEntity body, Optional<Persona> persona) {
        var worn = new ArrayList<String>();
        for (var slot : Gear.Slot.values()) {
            worn.add(id(body.getItemBySlot(SLOTS.get(slot))));
        }
        var head = body.getItemBySlot(EquipmentSlot.HEAD);
        var dye = head.get(DataComponents.DYED_COLOR);
        var mount = body.getVehicle() instanceof LivingEntity beast
                ? new Gear.Mount(BuiltInRegistries.ENTITY_TYPE.getKey(beast.getType()).toString(),
                        id(beast.getItemBySlot(EquipmentSlot.BODY)))
                : persona.flatMap(Persona::steed).map(Steed::mount).orElse(Gear.Mount.NONE);
        return new Gear(worn, dye == null ? Gear.UNDYED : dye.rgb() & 0xFFFFFF, mount);
    }

    /** What someone of {@code persona} wears and rides, as it dresses them; nothing for none. */
    public static Gear of(Optional<Persona> persona) {
        return persona.map(Gears::dressedBy).orElse(Gear.NONE);
    }

    private static Gear dressedBy(Persona persona) {
        var worn = new ArrayList<String>();
        for (var slot : Gear.Slot.values()) {
            worn.add(held(persona, SLOTS.get(slot)));
        }
        // The insignia travels as it is: the client dyes the helmet only if it takes dye, as applyPersona does.
        int dye = persona.insignia().map(color -> color & 0xFFFFFF).orElse(Gear.UNDYED);
        return new Gear(worn, dye, persona.steed().map(Steed::mount).orElse(Gear.Mount.NONE));
    }

    /** The slot's item; for a weapon of ours the one item that carries them all, as a body in the world tells it;
     * for a bow of ours, the real item its wood resolves to, since no seed decides it. */
    private static String held(Persona persona, EquipmentSlot slot) {
        return Optional.ofNullable(persona.equipment().get(slot)).map(Gears::id)
                .orElseGet(() -> persona.arms().containsKey(slot) ? WEAPON
                        : Optional.ofNullable(persona.bows().get(slot))
                                .flatMap(bow -> com.devscafe.citymustgrow.common.arms.BowItems.find(bow.wood()))
                                .map(Gears::id).orElse(""));
    }

    private static String id(ItemStack stack) {
        return stack.isEmpty() ? "" : id(stack.getItem());
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
