package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.core.quest.Quest;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * The sealed letters of the errands (decision missoes §11): a vanilla sheet of paper with a name,
 * a line of who it is for, a glint, and the mission's id in its custom data. No item of our own: a
 * vanilla client sees a named paper. Counted carried wherever it is in the player's inventory, and
 * taken from it once delivered.
 */
public final class QuestLetters {

    /** The custom data's key holding the mission's id. */
    static final String TAG = "citymustgrow_letter";

    private QuestLetters() {
    }

    /** The letter of {@code quest}, from {@code from} for the people of {@code to}. */
    public static ItemStack of(Quest quest, String from, String to) {
        var letter = new ItemStack(Items.PAPER);
        letter.set(DataComponents.CUSTOM_NAME, Component.translatable("citymustgrow.quest_letter.name", to));
        letter.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("citymustgrow.quest_letter.from", from))));
        letter.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        var tag = new CompoundTag();
        tag.putLong(TAG, quest.id());
        letter.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return letter;
    }

    /** The mission whose letter {@code stack} is, or -1 for anything else. */
    static long questOf(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? -1 : data.copyTag().getLongOr(TAG, -1);
    }

    /** The missions whose letters {@code player} carries. */
    public static Set<Long> carried(ServerPlayer player) {
        var letters = new TreeSet<Long>();
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            long quest = questOf(inventory.getItem(slot));
            if (quest >= 0) {
                letters.add(quest);
            }
        }
        return letters;
    }

    /** Takes {@code quest}'s letters out of {@code player}'s inventory: handed over. */
    public static void take(ServerPlayer player, long quest) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (questOf(inventory.getItem(slot)) == quest) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
    }
}
