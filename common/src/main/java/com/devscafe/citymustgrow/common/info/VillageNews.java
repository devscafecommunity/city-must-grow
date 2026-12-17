package com.devscafe.citymustgrow.common.info;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Village;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a village tells the players in it, in chat: that they arrived (with how to read its book
 * and trade at its stalls), and the moments its life changes, so a player sees it at work from
 * the first day. Translation keys: the client says it in the player's language.
 */
public final class VillageNews {

    private VillageNews() {
    }

    /** The player just walked into the village. */
    public static void welcome(ServerPlayer player, Village village) {
        player.sendSystemMessage(Component.translatable("citymustgrow.news.welcome", village.name(), village.population())
                .withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("citymustgrow.news.help",
                Component.keybind("key.citymustgrow.village_summary")).withStyle(ChatFormatting.GRAY));
    }

    public static void started(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.started", village.name(), building(building)));
    }

    public static void finished(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.finished", village.name(), building(building)));
    }

    /** The village wants to build but lacks materials: the player may sell them to it. */
    public static void wants(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.wants", village.name(), building(building)));
    }

    /** The village wants to build, and can pay, but finds no place for it on its land. */
    public static void noRoom(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.no_room", village.name(), building(building)));
    }

    /** The village improves one of its buildings where it stands: a {@code from} becomes an {@code into}. */
    public static void improving(ServerLevel level, Village village, ResourceId from, ResourceId into) {
        tell(level, village, Component.translatable("citymustgrow.news.improving", village.name(), building(from), building(into)));
    }

    /** The village joins two of its buildings into one: a {@code from} and its neighbour become an {@code into}. */
    public static void joining(ServerLevel level, Village village, ResourceId from, ResourceId neighbour, ResourceId into) {
        tell(level, village, Component.translatable("citymustgrow.news.joining", village.name(), building(from),
                building(neighbour), building(into)));
    }

    /** The village takes down a building that stands in the way of its main street. */
    public static void demolishing(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.demolishing", village.name(), building(building)));
    }

    public static void demolished(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.demolished", village.name(), building(building)));
    }

    /** The village became the capital of its kingdom, of {@code villages} villages. */
    public static void crowned(ServerLevel level, Village village, int villages) {
        tell(level, village, Component.translatable("citymustgrow.news.crowned", village.name(), villages));
    }

    /** The village's line has a capital now: the village is of its kingdom. */
    public static void joinedKingdom(ServerLevel level, Village village, String capital) {
        tell(level, village, Component.translatable("citymustgrow.news.joined_kingdom", village.name(), capital));
    }

    /** The village puts back what an attack took from one of its buildings (R3.12). */
    public static void repairing(ServerLevel level, Village village, ResourceId building) {
        tell(level, village, Component.translatable("citymustgrow.news.repairing", village.name(), building(building)));
    }

    /** The village rose to a level: what it is now, by name. */
    public static void levelUp(ServerLevel level, Village village, int reached) {
        tell(level, village, Component.translatable("citymustgrow.news.level_up", village.name(), levelName(reached)));
    }

    /** The village fell a level, seen short of its own for too long (decision historia-das-vilas §4). */
    public static void levelDown(ServerLevel level, Village village, int fell) {
        tell(level, village, Component.translatable("citymustgrow.news.level_down", village.name(), levelName(fell)));
    }

    /** The name of a level; a level a data pack added beyond the mod's own is called by its number. */
    public static Component levelName(int level) {
        return Component.translatableWithFallback("citymustgrow.level." + level, "level " + level);
    }

    public static void storehouse(ServerLevel level, Village village) {
        tell(level, village, Component.translatable("citymustgrow.news.storehouse", village.name()));
    }

    /** The village chest left the bell for the storehouse: whoever looks for it should know. */
    public static void storehouseMoved(ServerLevel level, Village village) {
        tell(level, village, Component.translatable("citymustgrow.news.storehouse.moved", village.name()));
    }

    private static void tell(ServerLevel level, Village village, Component message) {
        var center = village.site().center();
        var styled = message.copy().withStyle(ChatFormatting.YELLOW);
        for (var player : level.players()) {
            if (SettlementScanner.position(player.blockPosition()).horizontalDistanceSquared(center)
                    <= (long) VillageInfo.RADIUS * VillageInfo.RADIUS) {
                player.sendSystemMessage(styled);
            }
        }
    }

    private static Component building(ResourceId id) {
        return Component.translatableWithFallback("citymustgrow.building." + id.path(), id.path().replace('_', ' '));
    }
}
