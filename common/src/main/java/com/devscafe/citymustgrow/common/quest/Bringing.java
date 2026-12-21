package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.core.quest.Objective;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestLog;
import com.devscafe.citymustgrow.core.quest.QuestPlan;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Goods brought to someone for a mission (decision missoes §11, {@link Objective.Bring}): asked
 * about it, the person takes them out of the player's inventory into the village's store; with too
 * few, they say what is still missing and the step waits.
 */
final class Bringing {

    static final String LACKING = "citymustgrow.quest.bring.lacking";

    private Bringing() {
    }

    /**
     * What {@code person} says if mission {@code id} waits on them for goods {@code player} lacks;
     * empty (the goods handed and stored) if they have enough, or if nothing is brought to them.
     */
    static Optional<Line> lacking(ServerPlayer player, ServerLevel level, Village village, QuestLog log, long id, InhabitantId person,
                                  Function<Quest, QuestPlan> plans) {
        var bring = log.waiting(player.getUUID(), person, plans).stream().filter(talked -> talked.quest().id() == id).findFirst()
                .map(talked -> talked.step().objective())
                .filter(Objective.Bring.class::isInstance).map(Objective.Bring.class::cast);
        if (bring.isEmpty()) {
            return Optional.empty();
        }
        int carried = count(player, bring.get().item());
        if (carried < bring.get().count()) {
            return Optional.of(Line.of(LACKING, Line.Part.number(bring.get().count() - carried),
                    Line.Part.of(Line.Kind.ITEM, bring.get().item())));
        }
        take(player, bring.get().item(), bring.get().count());
        QuestRewards.store(level, village, bring.get().item(), bring.get().count());
        return Optional.empty();
    }

    /** How many of {@code item} the player carries. */
    static int count(ServerPlayer player, String item) {
        var inventory = player.getInventory();
        int count = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            count += is(stack, item) ? stack.getCount() : 0;
        }
        return count;
    }

    private static void take(ServerPlayer player, String item, int count) {
        var inventory = player.getInventory();
        int left = count;
        for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
            var stack = inventory.getItem(slot);
            if (is(stack, item)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        inventory.setChanged();
    }

    private static boolean is(ItemStack stack, String item) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(item);
    }
}
