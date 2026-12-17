package com.devscafe.citymustgrow.common.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.work.WorkerBody;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The iron tools the village's forge makes (decision {@code oficinas-vivas} §2): a gatherer of the
 * village's who sets out to work takes one of its trade's from the village's stock if it has one
 * and holds none, and works with it: every load it brings is half as much again. Every load wears
 * it; worn out after {@link #LOADS} loads, it breaks, and the gatherer is back to the stone tool of
 * its trade. Only the village's actors take tools (a villager's hands are its own).
 */
final class IronTools {

    /** Loads an iron tool lasts. */
    static final int LOADS = 24;

    private record Tools(Item iron, Item stone, ResourceId good) {
    }

    /** The tools of each trade; apart, so the arithmetic needs no game loaded. */
    private static final class Kit {
        static final Map<ResourceId, Tools> BY_JOB = Map.of(
                PhysicalWork.FARMER, new Tools(Items.IRON_HOE, Items.STONE_HOE, ResourceId.parse("minecraft:iron_hoe")),
                PhysicalWork.WOODCUTTER, new Tools(Items.IRON_AXE, Items.STONE_AXE, ResourceId.parse("minecraft:iron_axe")),
                PhysicalWork.MINER, new Tools(Items.IRON_PICKAXE, Items.STONE_PICKAXE, ResourceId.parse("minecraft:iron_pickaxe")));
    }

    private IronTools() {
    }

    /** The village's iron tool of the trade, taken from its stock into the actor's hand if it holds none. */
    static void take(Village village, ResourceId job, WorkerBody body, Runnable save) {
        var tools = Kit.BY_JOB.get(job);
        if (tools == null || !(body instanceof ActorBody actorBody)) {
            return;
        }
        var actor = actorBody.actor();
        if (actor.getMainHandItem().is(tools.iron()) || village.stockpile().amount(tools.good()) < 1) {
            return;
        }
        village.stockpile().withdrawUpTo(tools.good(), 1);
        actor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(tools.iron()));
        actor.setDropChance(EquipmentSlot.MAINHAND, 0);
        save.run();
    }

    /** What the worker brings, half as much again while it holds its trade's iron tool, which every load wears. */
    static Consumer<Map<ResourceId, Integer>> sharpened(ResourceId job, WorkerBody body, Consumer<Map<ResourceId, Integer>> delivery) {
        var tools = Kit.BY_JOB.get(job);
        if (tools == null || !(body instanceof ActorBody actorBody)) {
            return delivery;
        }
        var actor = actorBody.actor();
        return load -> {
            var held = actor.getMainHandItem();
            if (!held.is(tools.iron()) || load.isEmpty()) {
                delivery.accept(load);
                return;
            }
            var more = new TreeMap<ResourceId, Integer>();
            load.forEach((good, amount) -> more.put(good, more(amount)));
            delivery.accept(more);
            int wear = Math.max(1, held.getMaxDamage() / LOADS);
            if (held.getDamageValue() + wear >= held.getMaxDamage()) {
                actor.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(tools.stone()));
                actor.level().playSound(null, actor.blockPosition(), SoundEvents.ITEM_BREAK.value(), SoundSource.NEUTRAL, 0.8f, 1.0f);
            } else {
                held.setDamageValue(held.getDamageValue() + wear);
            }
        };
    }

    /** Half as much again, rounded up. */
    static int more(int amount) {
        return amount + (amount + 1) / 2;
    }
}
