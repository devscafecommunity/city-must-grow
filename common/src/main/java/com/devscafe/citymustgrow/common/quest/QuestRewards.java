package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.village.Village;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

/**
 * What the errands give beyond relations and the treasury's emeralds (decision missoes §11): what a
 * loot table rolls (data packs say what a bounty or a cache holds: skill books, coin, arms), goods
 * to the village's store, a line in its chronicle, the letter to carry.
 */
final class QuestRewards {

    private QuestRewards() {
    }

    /** What the loot table {@code table} rolls, into {@code player}'s inventory (dropped at their feet if full). */
    static void loot(ServerPlayer player, ServerLevel level, String table) {
        var id = Identifier.tryParse(table);
        if (id == null) {
            return;
        }
        var loot = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        if (loot == LootTable.EMPTY) {
            return;
        }
        loot.getRandomItems(new LootParams.Builder(level).create(LootContextParamSets.EMPTY)).forEach(stack -> give(player, stack));
    }

    /** {@code amount} of {@code resource} into the store of {@code village}, as much as it has room for. */
    static void store(ServerLevel level, Village village, String resource, int amount) {
        village.stockpile().store(ResourceId.parse(resource), amount);
        level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(village);
    }

    /** The village writes the errand in its chronicle, today. */
    static void chronicle(ServerLevel level, Village village, String key) {
        village.life().chronicle().record(village.day(), key, 1);
        level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(village);
    }

    /** {@code player} is handed {@code quest}'s letter for the place named {@code place}. */
    static void letter(ServerPlayer player, Village village, Quest quest, String place) {
        var to = quest.places().containsKey(place) ? quest.places().get(place).name() : "?";
        give(player, QuestLetters.of(quest, Quests.name(village, quest.giver()), to));
    }

    static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
