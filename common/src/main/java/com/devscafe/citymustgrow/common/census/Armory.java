package com.devscafe.citymustgrow.common.census;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What the village's forge made for its defense (decision {@code oficinas-vivas} §2): one of its
 * people who takes up arms is given, from the village's stock, the best of what it has that is
 * better than what the office gives: an iron chestplate (the armorer's) over a chainmail or leather
 * one, an iron sword (the weaponsmith's) over a stone or wooden one. An archer keeps its bow.
 */
final class Armory {

    private record Piece(EquipmentSlot slot, Item item, ResourceId good, List<Item> worse) {
    }

    private static final List<Piece> PIECES = List.of(
            new Piece(EquipmentSlot.CHEST, Items.IRON_CHESTPLATE, ResourceId.parse("minecraft:iron_chestplate"),
                    List.of(Items.AIR, Items.LEATHER_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE)),
            new Piece(EquipmentSlot.MAINHAND, Items.IRON_SWORD, ResourceId.parse("minecraft:iron_sword"),
                    List.of(Items.WOODEN_SWORD, Items.STONE_SWORD)));

    private Armory() {
    }

    /** Outfits a fighter of the village from its stock; whether it took anything. */
    static boolean outfit(Actor actor, Village village) {
        if (!actor.combatant()) {
            return false;
        }
        boolean took = false;
        for (var piece : PIECES) {
            var worn = actor.getItemBySlot(piece.slot());
            if (piece.worse().contains(worn.getItem()) && village.stockpile().amount(piece.good()) >= 1) {
                village.stockpile().withdrawUpTo(piece.good(), 1);
                actor.setItemSlot(piece.slot(), new ItemStack(piece.item()));
                actor.setDropChance(piece.slot(), 0);
                took = true;
            }
        }
        return took;
    }
}
