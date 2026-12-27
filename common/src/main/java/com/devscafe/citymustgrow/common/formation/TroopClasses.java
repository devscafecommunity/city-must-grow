package com.devscafe.citymustgrow.common.formation;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.core.formation.TroopClass;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * A soldier's class of troops, read from his persona (decision formacoes §2): a troop with a horse is
 * cavalry (on it or off it), a bow or crossbow in hand makes a shooter, the rest is infantry.
 */
public final class TroopClasses {

    private TroopClasses() {
    }

    public static TroopClass of(Personas personas, Actor body) {
        return body.persona().flatMap(personas::get).map(TroopClasses::of)
                .orElseGet(() -> TroopClass.of(false, body.holdsRangedWeapon()));
    }

    public static TroopClass of(Persona persona) {
        return TroopClass.of(persona.steed().isPresent(),
                persona.bows().containsKey(EquipmentSlot.MAINHAND) || persona.bows().containsKey(EquipmentSlot.OFFHAND)
                        || shoots(persona.equipment().get(EquipmentSlot.MAINHAND))
                        || shoots(persona.equipment().get(EquipmentSlot.OFFHAND)));
    }

    private static boolean shoots(Item item) {
        return item instanceof net.minecraft.world.item.BowItem || item == Items.CROSSBOW;
    }
}
